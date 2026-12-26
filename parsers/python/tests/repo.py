"""The recipes and contract files of this repository, as the tests of the parser read them. Not part of the package."""

import copy as _copy
import json
import os
import sys

_HERE = os.path.dirname(os.path.abspath(__file__))

# The tests read the parser of this folder, not one that may be installed on the computer.
sys.path.insert(0, os.path.join(os.path.dirname(_HERE), "src"))


def _find_root():
    """The top folder of the repository: the nearest one above that holds settings.gradle.kts and recipes."""
    folder = _HERE
    while True:
        if os.path.isfile(os.path.join(folder, "settings.gradle.kts")) and os.path.isdir(os.path.join(folder, "recipes")):
            return folder
        up = os.path.dirname(folder)
        if up == folder:
            raise RuntimeError("the tests of the parser run inside the PickyRelay repository: they read recipes/ and contracts/")
        folder = up


root = _find_root()


def bytes_of(file):
    """The bytes of a file of the repository; `file` is written from the top folder."""
    with open(os.path.join(root, *file.split("/")), "rb") as f:
        return f.read()


def text_of(file):
    return bytes_of(file).decode("utf-8")


def json_of(file):
    return json.loads(text_of(file))


def recipe_folders():
    """Every folder under recipes/ that holds a recipe, written from the top folder, in a fixed order."""
    found = []
    for folder, folders, files in os.walk(os.path.join(root, "recipes")):
        folders.sort()
        if "recipe.json" in files:
            found.append(os.path.relpath(folder, root).replace(os.sep, "/"))
    return sorted(found)


def json_files(folder):
    """The files of a folder that end in .json, in a fixed order."""
    return [folder + "/" + name for name in sorted(os.listdir(os.path.join(root, *folder.split("/")))) if name.endswith(".json")]


def copy(value):
    """A copy that can be changed without changing what it was copied from."""
    return _copy.deepcopy(value)
