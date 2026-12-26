"use strict";

/**
 * A stand-in for the parts of Google Apps Script that Code.gs uses, so that its tests can run on a computer.
 * It keeps what the code writes exactly as the code gave it. It is not Google Sheets: what a real sheet makes of a
 * value (a formula, a date, a number) is not played here, and the tests say so where it matters.
 */

const crypto = require("node:crypto");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

class Range {
  constructor(sheet, row, column, rows, columns) {
    Object.assign(this, { sheet, row, column, rows, columns });
  }

  setNumberFormat(format) {
    for (let r = this.row; r < this.row + this.rows; r++) {
      for (let c = this.column; c < this.column + this.columns; c++) this.sheet.formats.set(r + ":" + c, format);
    }
    return this;
  }

  createTextFinder(text) {
    const range = this;
    const finder = {
      caseMatters: false,
      wholeCell: false,
      matchCase(on) {
        finder.caseMatters = on;
        return finder;
      },
      matchEntireCell(on) {
        finder.wholeCell = on;
        return finder;
      },
      findNext() {
        const wanted = finder.caseMatters ? text : text.toLowerCase();
        for (let r = range.row; r < range.row + range.rows; r++) {
          for (let c = range.column; c < range.column + range.columns; c++) {
            const held = held_(range.sheet.cell(r, c));
            if (typeof held !== "string") continue;
            const cell = finder.caseMatters ? held : held.toLowerCase();
            if (finder.wholeCell ? cell === wanted : cell.includes(wanted)) return new Range(range.sheet, r, c, 1, 1);
          }
        }
        return null;
      },
    };
    return finder;
  }
}

/** What a cell holds: a text given with an apostrophe in front is that text without the apostrophe. */
function held_(value) {
  if (Object.prototype.toString.call(value) === "[object Date]") return new Date(value.getTime());
  return typeof value === "string" && value.startsWith("'") ? value.slice(1) : value;
}

class Sheet {
  constructor(name) {
    this.name = name;
    /** The rows as they were written, apostrophes and all. */
    this.rows = [];
    this.formats = new Map();
    this.frozen = 0;
    this.maxRows = 1000;
  }

  cell(row, column) {
    const cells = this.rows[row - 1];
    return cells === undefined || cells[column - 1] === undefined ? "" : cells[column - 1];
  }

  /** The rows as a person sees them in the sheet: texts without the apostrophe that marks them as texts. */
  held() {
    return this.rows.map((row) => row.map(held_));
  }

  getLastRow() {
    return this.rows.length;
  }

  getMaxRows() {
    return this.maxRows;
  }

  appendRow(values) {
    if (!Array.isArray(values)) throw new Error("appendRow takes a list");
    this.rows.push(Array.from(values));
    this.maxRows = Math.max(this.maxRows, this.rows.length);
    return this;
  }

  setFrozenRows(count) {
    this.frozen = count;
  }

  getRange(row, column, rows = 1, columns = 1) {
    if (![row, column, rows, columns].every((n) => Number.isInteger(n) && n >= 1)) throw new Error("a range starts at 1 and holds at least one cell");
    if (row + rows - 1 > this.maxRows) throw new Error("the range is outside the sheet");
    return new Range(this, row, column, rows, columns);
  }
}

class Spreadsheet {
  constructor(locale) {
    this.locale = locale;
    this.sheets = new Map();
  }

  getSpreadsheetLocale() {
    return this.locale;
  }

  getSheetByName(name) {
    return this.sheets.has(name) ? this.sheets.get(name) : null;
  }

  insertSheet(name) {
    if (this.sheets.has(name)) throw new Error("a sheet with this name is already there");
    const sheet = new Sheet(name);
    this.sheets.set(name, sheet);
    return sheet;
  }
}

/** The signature a phone makes (contracts/signing.md §2), worked out apart from Code.gs. */
function sign(key, timestamp, body) {
  return "v1=" + crypto.createHmac("sha256", Buffer.from(key.replace(/[ \t\r\n]/g, ""), "utf8")).update(timestamp + ".").update(Buffer.from(body, "utf8")).digest("hex");
}

/**
 * Code.gs as Apps Script would run it, bound to a new spreadsheet.
 *
 * @param {{key?: string, locale?: string, now?: number}} [options] the KEY line as a person would fill it in, the
 *   locale of the spreadsheet, and the time (milliseconds since 1970)
 */
function deploy(options = {}) {
  const book = new Spreadsheet(options.locale === undefined ? "ko_KR" : options.locale);
  const state = { book, busy: false, locks: 0, releases: 0, now: options.now === undefined ? Date.now() : options.now, noBook: false };
  const globals = {
    SpreadsheetApp: {
      getActiveSpreadsheet() {
        if (state.noBook) throw new Error("no spreadsheet");
        return book;
      },
    },
    LockService: {
      getScriptLock() {
        return {
          tryLock(ms) {
            if (!Number.isInteger(ms) || ms <= 0) throw new Error("tryLock takes milliseconds");
            if (state.busy) return false;
            state.locks++;
            return true;
          },
          releaseLock() {
            state.releases++;
          },
        };
      },
    },
    ContentService: {
      MimeType: { JSON: "application/json" },
      createTextOutput(text) {
        const output = {
          text: String(text),
          mimeType: "text/plain",
          setMimeType(type) {
            output.mimeType = type;
            return output;
          },
          getContent() {
            return output.text;
          },
        };
        return output;
      },
    },
    Utilities: {
      Charset: { UTF_8: "UTF-8" },
      // Apps Script gives the bytes as numbers from -128 to 127.
      computeHmacSha256Signature(value, key, charset) {
        if (typeof value !== "string" || typeof key !== "string" || charset !== "UTF-8") throw new Error("texts and a charset are expected");
        return Array.from(new Int8Array(crypto.createHmac("sha256", Buffer.from(key, "utf8")).update(Buffer.from(value, "utf8")).digest()));
      },
    },
  };
  const context = vm.createContext(globals);
  let code = fs.readFileSync(path.join(__dirname, "..", "Code.gs"), "utf8");
  if (options.key !== undefined) {
    const line = 'var KEY = "";';
    if (code.split(line).length !== 2) throw new Error("Code.gs must hold the line " + line + " once");
    code = code.replace(line, "var KEY = " + JSON.stringify(options.key) + ";");
  }
  vm.runInContext(code, context, { filename: "Code.gs" });
  // The clock of the script.
  vm.runInContext("now_ = function () { return new Date(__now()); };", context);
  context.__now = () => state.now;

  /** What Apps Script hands to doPost for a POST of `body` to the address with these values behind it. */
  const request = (body, parameter = {}) => ({
    parameter,
    postData: body === undefined ? undefined : { contents: body, type: "application/json", length: Buffer.byteLength(body) },
  });

  return {
    state,
    book,
    context,
    /** Sends `body` as a phone with `key` would at the time of the script; the answer as the app reads it. */
    post(body, key, changes = {}) {
      const timestamp = changes.timestamp === undefined ? String(Math.floor(state.now / 1000)) : changes.timestamp;
      const parameter = {};
      if (key !== undefined && key !== null) {
        parameter.pickyrelay_ts = timestamp;
        parameter.pickyrelay_sig = changes.signature === undefined ? sign(key, timestamp, body) : changes.signature;
      }
      return this.answer(context.doPost(request(changes.body === undefined ? body : changes.body, parameter)));
    },
    raw(e) {
      return this.answer(context.doPost(e));
    },
    get() {
      return this.answer(context.doGet({ parameter: {} }));
    },
    /** The whole answer must be JSON: that is how the app tells a sheet's answer from a sign-in page. */
    answer(output) {
      if (output.mimeType !== "application/json") throw new Error("the answer must be JSON");
      return JSON.parse(output.getContent());
    },
    sheet(name) {
      return book.getSheetByName(name);
    },
  };
}

module.exports = { deploy, sign };
