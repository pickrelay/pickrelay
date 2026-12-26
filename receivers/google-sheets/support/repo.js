"use strict";

/** The contract files of this repository, as the tests of the receiver read them. */

const fs = require("node:fs");
const path = require("node:path");

/** The top folder of the repository: the nearest one above that holds settings.gradle.kts and contracts. */
function findRoot() {
  let dir = __dirname;
  for (;;) {
    if (fs.existsSync(path.join(dir, "settings.gradle.kts")) && fs.existsSync(path.join(dir, "contracts"))) return dir;
    const up = path.dirname(dir);
    if (up === dir) throw new Error("the tests of the receiver run inside the PickyRelay repository: they read contracts/");
    dir = up;
  }
}

const root = findRoot();

/** The text of a file of the repository; `file` is written from the top folder. */
function text(file) {
  return fs.readFileSync(path.join(root, file), "utf8");
}

function json(file) {
  return JSON.parse(text(file));
}

/** The names of the files of a folder that end in .json, in a fixed order. */
function jsonFiles(dir) {
  return fs.readdirSync(path.join(root, dir)).filter((name) => name.endsWith(".json")).sort().map((name) => dir + "/" + name);
}

module.exports = { root, text, json, jsonFiles };
