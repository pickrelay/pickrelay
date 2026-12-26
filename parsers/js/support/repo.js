"use strict";

/** The recipes and contract files of this repository, as the tests of the parser read them. Not part of the package. */

const fs = require("node:fs");
const path = require("node:path");

/** The top folder of the repository: the nearest one above that holds settings.gradle.kts and recipes. */
function findRoot() {
  let dir = __dirname;
  for (;;) {
    if (fs.existsSync(path.join(dir, "settings.gradle.kts")) && fs.existsSync(path.join(dir, "recipes"))) return dir;
    const up = path.dirname(dir);
    if (up === dir) throw new Error("the tests of the parser run inside the PickyRelay repository: they read recipes/ and contracts/");
    dir = up;
  }
}

const root = findRoot();

/** The bytes of a file of the repository; `file` is written from the top folder. */
function bytes(file) {
  return fs.readFileSync(path.join(root, file));
}

function text(file) {
  return bytes(file).toString("utf8");
}

function json(file) {
  return JSON.parse(text(file));
}

/** Every folder under recipes/ that holds a recipe, written from the top folder, in a fixed order. */
function recipeFolders() {
  const found = [];
  const walk = (dir) => {
    const names = fs.readdirSync(path.join(root, dir)).sort();
    if (names.includes("recipe.json")) found.push(dir);
    for (const name of names) {
      if (fs.statSync(path.join(root, dir, name)).isDirectory()) walk(dir + "/" + name);
    }
  };
  walk("recipes");
  return found;
}

/** The names of the files of a folder that end in .json, in a fixed order. */
function jsonFiles(dir) {
  return fs.readdirSync(path.join(root, dir)).filter((name) => name.endsWith(".json")).sort().map((name) => dir + "/" + name);
}

/** A copy that can be changed without changing what it was copied from. */
function copy(value) {
  return JSON.parse(JSON.stringify(value));
}

module.exports = { root, bytes, text, json, recipeFolders, jsonFiles, copy };
