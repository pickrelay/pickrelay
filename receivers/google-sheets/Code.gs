/**
 * PickyRelay → Google Sheets
 *
 * 구글 시트가 PickyRelay 앱이 보내는 문자 · 앱 알림을 받아 한 줄씩 적습니다.
 * 붙여 넣는 법은 PickyRelay 저장소의 receivers/google-sheets/README.md 에 있습니다.
 *
 * A Google Sheet takes the texts and app notifications the PickyRelay app sends and writes one row for each.
 * How to set it up: receivers/google-sheets/README.en.md in the PickyRelay repository.
 *
 * What arrives is described there in contracts/event (schema 1) and contracts/signing.md §3.
 *
 * SPDX-License-Identifier: Apache-2.0
 *
 * 이 코드는 붙여 넣은 시트 하나만 읽고 씁니다. 아래 한 줄이 있어서 구글도 그 시트 하나에 대한 허락만 묻습니다.
 * This code reads and writes only the sheet it is pasted into. The line below makes Google ask for that sheet alone.
 *
 * @OnlyCurrentDoc
 */

// ── 고칠 곳은 이 한 줄뿐입니다 · This is the only line to change ───────────────────────────────────────────
//
// 앱의 '보낼 곳'에 넣은 비밀 열쇠와 똑같은 글자를 따옴표 사이에 넣으세요. 띄어쓰기는 있어도 됩니다.
// 넣어 두면 내 폰이 보낸 것만 적습니다. 비워 두면 이 주소를 아는 누구나 줄을 보탤 수 있습니다.
//
// Put the secret key you entered in the app between the quotes; spaces do not matter.
// With a key, only what your phone sent is written. Without one, anyone who knows the address can add rows.
var KEY = "";

// ── 아래는 고치지 않아도 됩니다 · Nothing below needs changing ──────────────────────────────────────────────

/** The tab real events go to, and the tab for what "Send a test" sends. Each is made when first needed. */
var SHEET = "PickyRelay";
var TEST_SHEET = "PickyRelay test";

/** A send is taken only when its time is at most this far from now (contracts/signing.md §2). */
var MAX_AGE_SECONDS = 300;

/** How long one send waits for another to finish writing. The app waits longer than this for an answer, and sends again later when told "busy". */
var LOCK_WAIT_MS = 20000;

/** A cell holds at most 50,000 characters. */
var MAX_CELL = 49000;

var EVENT_ID = /^[0-7][0-9A-HJKMNP-TV-Z]{25}$/;
var TIME = /^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\.[0-9]+)?(Z|[+-][0-9]{2}:[0-9]{2})$/;
var DECIMAL = /^-?[0-9]+(\.[0-9]+)?$/;
var DATE_FORMAT = "yyyy-mm-dd hh:mm:ss";

/**
 * The columns, left to right: [what it holds, the title in Korean, the title in English].
 * The first DATE_COLUMNS of them hold a date and time.
 */
var DATE_COLUMNS = 3;
var COLUMNS = [
  ["added", "적은 시각", "Added"],
  ["occurredAt", "거래 시각", "Occurred"],
  ["receivedAt", "받은 시각", "Received"],
  ["type", "종류", "Type"],
  ["institution", "기관", "Institution"],
  ["direction", "구분", "Direction"],
  ["amount", "금액", "Amount"],
  ["currency", "통화", "Currency"],
  ["counterparty", "상대", "Counterparty"],
  ["balance", "잔액", "Balance"],
  ["accountMask", "계좌", "Account"],
  ["source", "받은 길", "Source"],
  ["from", "보낸 곳", "From"],
  ["title", "제목", "Title"],
  ["text", "원문", "Text"],
  ["redacted", "가려짐", "Hidden"],
  ["recipe", "레시피", "Recipe"],
  ["rule", "규칙", "Rule"],
  ["confidence", "확실함", "Confidence"],
  ["extra", "그 밖", "Extra"],
  ["dedupeKey", "같은 거래 열쇠", "Dedupe key"],
  ["eventId", "eventId", "eventId"]
];

/** Why a send was not taken, as the app shows it: [in Korean, in English]. */
var REASONS = {
  "no-body": ["보낸 내용이 없어요.", "Nothing was sent."],
  "no-signature": [
    "이 시트는 비밀 열쇠를 확인해요. 앱의 '보낼 곳'에 같은 열쇠를 넣어 주세요.",
    "This sheet checks the secret key. Enter the same key in the app."
  ],
  "wrong-signature": [
    "열쇠가 달라요. 앱에 넣은 열쇠와 Code.gs 맨 위의 KEY가 같은지 봐 주세요.",
    "The keys differ. Check that the key in the app and KEY at the top of Code.gs are the same."
  ],
  "old": [
    "보낸 시각이 지금과 5분 넘게 달라요. 폰의 시계를 맞춰 주세요.",
    "The time of sending is more than 5 minutes from now. Check the clock of the phone."
  ],
  "not-json": ["PickyRelay 앱이 보내는 모양이 아니에요.", "This is not what the PickyRelay app sends."],
  "not-an-event": ["PickyRelay 앱이 보내는 모양이 아니에요.", "This is not what the PickyRelay app sends."],
  "newer-schema": [
    "앱이 새 모양으로 보내요. 새 Code.gs를 붙여 넣고 다시 배포해 주세요.",
    "The app sends a newer shape. Paste the newer Code.gs and deploy again."
  ],
  "busy": ["시트가 다른 줄을 적는 중이에요. 앱이 곧 다시 보내요.", "The sheet is busy writing. The app will send again."],
  "post-only": [
    "PickyRelay 앱이 보내는 주소예요. 이 주소를 앱의 '보낼 곳'에 넣어 주세요.",
    "This is an address for the PickyRelay app. Enter it in the app as the place to send to."
  ],
  "script-error": ["시트의 코드에서 문제가 생겼어요.", "The code of the sheet ran into a problem."]
};

/** The app sends here. The answer is always JSON; the app counts a send as taken only when it says "ok": true. */
function doPost(e) {
  var result;
  try {
    result = receive_(e);
  } catch (err) {
    result = refuse_("script-error");
    result.detail = String(err && err.message ? err.message : err);
  }
  return answer_(result);
}

/** Opening the address in a browser. Nothing is written, and the answer is never "ok": true. */
function doGet() {
  return answer_(refuse_("post-only"));
}

function receive_(e) {
  var body = e && e.postData && typeof e.postData.contents === "string" ? e.postData.contents : "";
  if (body === "") return refuse_("no-body");

  var key = String(KEY).replace(/[ \t\r\n]/g, "");
  if (key !== "") {
    var problem = signatureProblem_(e.parameter || {}, body, key);
    if (problem !== null) return refuse_(problem);
  }

  var event;
  try {
    event = JSON.parse(body);
  } catch (err) {
    return refuse_("not-json");
  }
  if (!isObject_(event)) return refuse_("not-an-event");
  if (event.schema !== 1) return refuse_(typeof event.schema === "number" ? "newer-schema" : "not-an-event");
  if (typeof event.eventId !== "string" || !EVENT_ID.test(event.eventId) || typeof event.test !== "boolean") return refuse_("not-an-event");
  var parsed = isObject_(event.parsed) && typeof event.parsed.type === "string" ? event.parsed : null;
  var raw = isObject_(event.raw) ? event.raw : null;
  if (parsed === null && raw === null) return refuse_("not-an-event");

  // One send at a time: two sends of the same event must not both find it missing and both write it.
  var lock = LockService.getScriptLock();
  if (!lock.tryLock(LOCK_WAIT_MS)) return refuse_("busy");
  try {
    var sheet = sheetFor_(event.test);
    // The app sends an event again when it got no answer. It is told "ok" again, and written once.
    if (isWritten_(sheet, event.eventId)) return { ok: true, duplicate: true };
    sheet.appendRow(rowOf_(event, parsed, raw));
    // Every row shows its dates the same way, also the rows the sheet grows by.
    sheet.getRange(sheet.getLastRow(), 1, 1, DATE_COLUMNS).setNumberFormat(DATE_FORMAT);
    return { ok: true };
  } finally {
    lock.releaseLock();
  }
}

/**
 * Null when the send is signed with `key` and fresh; else why not (contracts/signing.md §2 and §3).
 * Apps Script cannot read headers, so the app also puts the time and the signature behind the address.
 */
function signatureProblem_(parameter, body, key) {
  var timestamp = String(parameter.pickyrelay_ts || "");
  var given = String(parameter.pickyrelay_sig || "");
  if (given === "") return "no-signature";
  if (!/^[0-9]{1,12}$/.test(timestamp)) return "wrong-signature";
  var expected = "v1=" + hex_(Utilities.computeHmacSha256Signature(timestamp + "." + body, key, Utilities.Charset.UTF_8));
  // Several signatures may come, joined by commas (v1=…,v2=…): one of them must be ours.
  var parts = given.split(",");
  var fits = false;
  for (var i = 0; i < parts.length; i++) {
    if (sameText_(parts[i].replace(/^[ \t]+|[ \t]+$/g, ""), expected)) fits = true;
  }
  if (!fits) return "wrong-signature";
  if (Math.abs(now_().getTime() / 1000 - Number(timestamp)) > MAX_AGE_SECONDS) return "old";
  return null;
}

/** Whether two texts are the same, taking the same time wherever they differ. */
function sameText_(a, b) {
  if (a.length !== b.length) return false;
  var different = 0;
  for (var i = 0; i < a.length; i++) different |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return different === 0;
}

function hex_(bytes) {
  var out = "";
  for (var i = 0; i < bytes.length; i++) out += ("0" + (bytes[i] & 255).toString(16)).slice(-2);
  return out;
}

/** The tab for real events or for test sends, with its row of titles. */
function sheetFor_(test) {
  var book = SpreadsheetApp.getActiveSpreadsheet();
  var name = test ? TEST_SHEET : SHEET;
  var sheet = book.getSheetByName(name);
  if (sheet === null) sheet = book.insertSheet(name);
  if (sheet.getLastRow() === 0) {
    var korean = isKorean_(book);
    var titles = [];
    for (var i = 0; i < COLUMNS.length; i++) titles.push(COLUMNS[i][korean ? 1 : 2]);
    sheet.appendRow(titles);
    sheet.setFrozenRows(1);
  }
  return sheet;
}

function isKorean_(book) {
  return String(book.getSpreadsheetLocale()).toLowerCase().indexOf("ko") === 0;
}

/** Whether a row for this event is already there. */
function isWritten_(sheet, eventId) {
  var rows = sheet.getLastRow() - 1;
  if (rows < 1) return false;
  var column = columnOf_("eventId");
  return sheet.getRange(2, column, rows, 1).createTextFinder(eventId).matchCase(true).findNext() !== null;
}

function columnOf_(name) {
  for (var i = 0; i < COLUMNS.length; i++) if (COLUMNS[i][0] === name) return i + 1;
  throw new Error("no column " + name);
}

/** The cells of one event, in the order of COLUMNS. */
function rowOf_(event, parsed, raw) {
  var transaction = parsed !== null && parsed.type === "transaction.v1" ? parsed : null;
  // A chat message that came without its original text carries the same things itself.
  var message = parsed !== null && parsed.type === "message.v1" && raw === null ? parsed : null;
  var cells = {
    added: now_(),
    type: text_(parsed !== null ? parsed.type : "raw.v1"),
    recipe: isObject_(event.recipe) ? text_(named_(event.recipe.id, event.recipe.version)) : "",
    eventId: text_(event.eventId)
  };
  if (transaction !== null) {
    cells.occurredAt = date_(transaction.occurredAt);
    cells.institution = text_(transaction.institution);
    cells.direction = text_(transaction.direction);
    cells.amount = number_(transaction.amount);
    cells.currency = text_(transaction.currency);
    cells.counterparty = text_(transaction.counterparty);
    cells.balance = number_(transaction.balance);
    cells.accountMask = text_(transaction.accountMask);
    cells.rule = text_(named_(transaction.rule, transaction.ruleVersion));
    cells.confidence = text_(transaction.confidence);
    cells.dedupeKey = text_(transaction.dedupeKey);
    cells.extra = isObject_(transaction.extra) && Object.keys(transaction.extra).length > 0 ? text_(JSON.stringify(transaction.extra)) : "";
  } else if (parsed !== null) {
    // A shape this code does not know by name: everything it says is kept in one cell.
    cells.extra = text_(JSON.stringify(parsed));
  }
  if (raw !== null) {
    cells.receivedAt = date_(raw.receivedAt);
    cells.source = text_(raw.source);
    cells.from = text_(raw.source === "push" ? raw.app : raw.from);
    cells.title = text_(raw.title);
    cells.text = text_(raw.text);
    cells.redacted = raw.redacted === true ? true : "";
  } else if (message !== null) {
    cells.receivedAt = date_(message.receivedAt);
    cells.source = text_("push");
    cells.from = text_(message.app);
    cells.title = text_(message.title);
    cells.text = text_(message.text);
  }
  var row = [];
  for (var i = 0; i < COLUMNS.length; i++) {
    var value = cells[COLUMNS[i][0]];
    row.push(value === undefined ? "" : value);
  }
  return row;
}

/** A recipe or a rule with its version: "kr.bank.transactions v3". */
function named_(id, version) {
  if (typeof id !== "string") return "";
  return typeof version === "number" ? id + " v" + version : id;
}

/**
 * A text exactly as it is. A sheet reads what is put into a cell the way it reads what a person types: "=1+1" would be
 * a formula, "0212345678" a number without its first zero, "1/2" a date. The apostrophe in front tells the sheet that
 * this is a text; it is not part of what the cell holds.
 */
function text_(value) {
  if (value === null || value === undefined) return "";
  var text = String(value).replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g, " ");
  if (text === "") return "";
  if (text.length > MAX_CELL) text = text.substring(0, MAX_CELL - 1) + "…";
  return "'" + text;
}

/** An amount as a number the sheet can add up. One too long to be kept exactly stays a text, so that no digit is lost. */
function number_(value) {
  if (typeof value !== "string" || !DECIMAL.test(value)) return text_(value);
  var digits = value.replace(/[-.]/g, "").replace(/^0+/, "");
  return digits.length <= 15 ? Number(value) : text_(value);
}

/** A moment as the sheet's own date and time, shown in the time zone of the spreadsheet. */
function date_(value) {
  if (typeof value !== "string" || !TIME.test(value)) return text_(value);
  var date = new Date(value);
  return isNaN(date.getTime()) ? text_(value) : date;
}

function isObject_(value) {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function now_() {
  return new Date();
}

/** A send that was not taken: nothing was written. `error` is for programs, `message` for people. */
function refuse_(why) {
  var korean = false;
  try {
    korean = isKorean_(SpreadsheetApp.getActiveSpreadsheet());
  } catch (err) {
    // Without the spreadsheet the message is in English.
  }
  return { ok: false, error: why, message: REASONS[why][korean ? 0 : 1] };
}

function answer_(result) {
  return ContentService.createTextOutput(JSON.stringify(result)).setMimeType(ContentService.MimeType.JSON);
}
