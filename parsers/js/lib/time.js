"use strict";

/**
 * Times of day in a time zone (contracts/recipe/reading.md §6, occurredAt). A text says "12/03 09:12" and no zone;
 * the recipe names the zone, and the rules of that zone come from the runtime (Intl).
 */

const DAY_MS = 24 * 60 * 60 * 1000;

/** Only years of this century are read. Outside it the zone rules of the engines no longer agree. */
const FIRST_YEAR = 2000;
const LAST_YEAR = 2099;

/**
 * UTC, or a name that starts with a continent or an ocean. Other names of the database (EST, ROK, Etc/GMT+9, US/…)
 * are not known to every engine, so recipes do not use them.
 */
const ZONE_NAME = /^(UTC|(Africa|America|Antarctica|Asia|Atlantic|Australia|Europe|Indian|Pacific)(\/[A-Za-z0-9_+-]+){1,2})$/;

/** Moments further from 1970 than this cannot be told as a date here. */
const MAX_MS = 8.6e15;

/** A time zone as its IANA name says it. */
class Zone {
  /**
   * @param {string} name UTC, or such as Asia/Seoul, spelled as the time zone database spells it
   * @throws {RangeError} when it is no such name, or the runtime does not know it
   */
  constructor(name) {
    if (typeof name !== "string" || !ZONE_NAME.test(name)) throw new RangeError("not a time zone name: " + name);
    this.name = name;
    this.format = new Intl.DateTimeFormat("en-US", {
      timeZone: name,
      calendar: "gregory",
      numberingSystem: "latn",
      hourCycle: "h23",
      year: "numeric",
      month: "numeric",
      day: "numeric",
      hour: "numeric",
      minute: "numeric",
      second: "numeric",
    });
    // The runtime takes Asia/seoul for Asia/Seoul; the app does not. A name is taken only as it is spelled.
    // (The runtime does not tell how a second name of a zone is spelled, so Asia/kolkata for Asia/Kolkata is not
    // caught here. The app and the Python parser refuse it, and every recipe of a list is read by all three
    // before it goes out.)
    const known = this.format.resolvedOptions().timeZone;
    if (known !== name && known.toLowerCase() === name.toLowerCase()) throw new RangeError("not a time zone name: " + name);
  }

  /** The date and time of day in this zone at the moment `ms`, as if they were UTC: a number to count with. */
  wall(ms) {
    let year = 0;
    let month = 0;
    let day = 0;
    let hour = 0;
    let minute = 0;
    let second = 0;
    for (const part of this.format.formatToParts(new Date(ms))) {
      switch (part.type) {
        case "year":
          year = Number(part.value);
          break;
        case "month":
          month = Number(part.value);
          break;
        case "day":
          day = Number(part.value);
          break;
        case "hour":
          hour = Number(part.value) % 24;
          break;
        case "minute":
          minute = Number(part.value);
          break;
        case "second":
          second = Number(part.value);
          break;
        default:
      }
    }
    return Date.UTC(year, month - 1, day, hour, minute, second);
  }

  /** The year in this zone at the moment `ms`; null when the moment is out of reach. */
  yearAt(ms) {
    if (!(Math.abs(ms) <= MAX_MS)) return null;
    return new Date(this.wall(ms)).getUTCFullYear();
  }

  /** How far this zone is ahead of UTC at the moment `ms`, in milliseconds. Moments are counted to the second. */
  offsetAt(ms) {
    return this.wall(ms) - Math.floor(ms / 1000) * 1000;
  }

  /**
   * How far this zone is ahead of UTC when its clocks show `wall` (a time of day counted as if it were UTC).
   * For a time the zone skips or has twice, the offset before the change.
   */
  offsetOfWall(wall) {
    const before = this.offsetAt(wall - DAY_MS);
    const after = this.offsetAt(wall + DAY_MS);
    if (before === after) return before;
    // The clocks change within a day of this time. The offset after the change is the one only when the time
    // exists with it and not with the offset before.
    const fitsBefore = this.offsetAt(wall - before) === before;
    const fitsAfter = this.offsetAt(wall - after) === after;
    return !fitsBefore && fitsAfter ? after : before;
  }
}

function two(n) {
  return n < 10 ? "0" + n : String(n);
}

/**
 * The moment the clocks of `zone` show the given date and time; null when there is no such date or the year is not
 * of this century.
 *
 * @returns {null | {text: string, utcMinute: string, ms: number}} `text` with its offset
 *   (2026-11-04T23:34:00+09:00, or …Z without one), `utcMinute` the same moment in UTC to the minute (yyyyMMddHHmm)
 */
function momentAt(zone, year, month, day, hour, minute, second) {
  if (year < FIRST_YEAR || year > LAST_YEAR) return null;
  const wall = Date.UTC(year, month - 1, day, hour, minute, second);
  const check = new Date(wall);
  if (check.getUTCMonth() !== month - 1 || check.getUTCDate() !== day) return null;
  const offset = zone.offsetOfWall(wall);
  const ms = wall - offset;
  const minutes = Math.round(Math.abs(offset) / 60000);
  const offsetText = minutes === 0 ? "Z" : (offset < 0 ? "-" : "+") + two(Math.floor(minutes / 60)) + ":" + two(minutes % 60);
  const text = year + "-" + two(month) + "-" + two(day) + "T" + two(hour) + ":" + two(minute) + ":" + two(second) + offsetText;
  const utc = new Date(ms);
  const utcMinute =
    utc.getUTCFullYear() + two(utc.getUTCMonth() + 1) + two(utc.getUTCDate()) + two(utc.getUTCHours()) + two(utc.getUTCMinutes());
  return { text, utcMinute, ms };
}

const ISO = /^([0-9]{4})-([0-9]{2})-([0-9]{2})T([0-9]{2}):([0-9]{2}):([0-9]{2})(?:\.[0-9]+)?(Z|[+-][0-9]{2}:[0-9]{2})$/;

/**
 * The moment of a time written with its offset, as events write it (2026-12-19T09:14:07+09:00), in milliseconds
 * since 1970, to the second. Null when the text is not such a time.
 *
 * @param {string} text
 * @returns {number | null}
 */
function parseIso(text) {
  const m = ISO.exec(text);
  if (m === null) return null;
  const [year, month, day, hour, minute, second] = [1, 2, 3, 4, 5, 6].map((k) => Number(m[k]));
  if (year < 1 || month < 1 || month > 12 || day < 1 || hour > 23 || minute > 59 || second > 59) return null;
  const wall = new Date(0);
  wall.setUTCFullYear(year, month - 1, day);
  wall.setUTCHours(hour, minute, second, 0);
  if (wall.getUTCFullYear() !== year || wall.getUTCMonth() !== month - 1 || wall.getUTCDate() !== day) return null;
  let offset = 0;
  if (m[7] !== "Z") {
    const oh = Number(m[7].slice(1, 3));
    const om = Number(m[7].slice(4, 6));
    if (oh > 18 || om > 59) return null;
    offset = (m[7][0] === "-" ? -1 : 1) * (oh * 60 + om) * 60000;
  }
  return wall.getTime() - offset;
}

module.exports = { Zone, momentAt, parseIso, FIRST_YEAR, LAST_YEAR };
