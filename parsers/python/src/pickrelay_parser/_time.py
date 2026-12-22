"""Times of day in a time zone (contracts/recipe/reading.md §6, occurredAt).

A text says "12/03 09:12" and no zone; the recipe names the zone, and the rules of that zone come from the time zone
database of the computer (zoneinfo).
"""

from __future__ import annotations

import calendar
import re
import zoneinfo
from datetime import datetime, timedelta, timezone
from typing import NamedTuple, Optional

FIRST_YEAR = 2000
LAST_YEAR = 2099
"""Only years of this century are read. Outside it the zone rules of the engines no longer agree."""

# UTC, or a name that starts with a continent or an ocean. Other names of the database (EST, ROK, Etc/GMT+9, US/…)
# are not known to every engine, so recipes do not use them.
_ZONE_NAME = re.compile(
    r"UTC|(Africa|America|Antarctica|Asia|Atlantic|Australia|Europe|Indian|Pacific)(/[A-Za-z0-9_+-]+){1,2}"
)
_known_names: Optional[frozenset] = None


class Zone:
    """A time zone as its IANA name says it."""

    def __init__(self, name: str) -> None:
        """`name` is UTC or such as Asia/Seoul, spelled as the time zone database spells it.

        Raises ValueError when it is no such name, or this computer does not know it.
        """
        global _known_names
        if not isinstance(name, str) or not _ZONE_NAME.fullmatch(name):
            raise ValueError("not a time zone name: %r" % (name,))
        if _known_names is None:
            # A name is taken only as it is spelled: some file systems would also open asia/seoul.
            _known_names = frozenset(zoneinfo.available_timezones())
        if not _known_names:
            # Not a fault of the recipe: said aloud, so that no recipe is skipped in silence.
            raise RuntimeError("this computer has no time zone data: install the tzdata package (pip install tzdata)")
        if name not in _known_names:
            raise ValueError("not a time zone name: %r" % (name,))
        try:
            self._zone = zoneinfo.ZoneInfo(name)
        except (KeyError, ValueError, OSError) as e:
            raise ValueError("not a time zone name: %r" % (name,)) from e
        self.name = name

    def year_at(self, ms: int) -> Optional[int]:
        """The year in this zone at the moment `ms` (milliseconds since 1970); None when it is out of reach."""
        try:
            return (datetime(1970, 1, 1, tzinfo=timezone.utc) + timedelta(seconds=ms // 1000)).astimezone(self._zone).year
        except (OverflowError, ValueError, OSError):
            return None

    def offset_of_wall(self, wall: datetime) -> timedelta:
        """How far this zone is ahead of UTC when its clocks show `wall`. For a time the zone skips or has twice,
        the offset before the change."""
        offset = wall.replace(tzinfo=self._zone, fold=0).utcoffset()
        return offset if offset is not None else timedelta(0)


class Moment(NamedTuple):
    text: str
    """The moment with its offset: 2026-11-04T23:34:00+09:00, or …Z without one."""
    utc_minute: str
    """The same moment in UTC, to the minute: yyyyMMddHHmm."""
    ms: int
    """Milliseconds since 1970."""


def moment_at(zone: Zone, year: int, month: int, day: int, hour: int, minute: int, second: int) -> Optional[Moment]:
    """The moment the clocks of `zone` show the given date and time; None when there is no such date or the year is
    not of this century."""
    if year < FIRST_YEAR or year > LAST_YEAR:
        return None
    try:
        wall = datetime(year, month, day, hour, minute, second)
    except ValueError:
        return None
    offset = zone.offset_of_wall(wall)
    utc = wall - offset
    minutes = round(abs(offset.total_seconds()) / 60)
    if minutes == 0:
        offset_text = "Z"
    else:
        offset_text = "%s%02d:%02d" % ("-" if offset.total_seconds() < 0 else "+", minutes // 60, minutes % 60)
    text = "%04d-%02d-%02dT%02d:%02d:%02d%s" % (year, month, day, hour, minute, second, offset_text)
    return Moment(text, utc.strftime("%Y%m%d%H%M"), calendar.timegm(utc.timetuple()) * 1000)


_ISO = re.compile(
    r"([0-9]{4})-([0-9]{2})-([0-9]{2})T([0-9]{2}):([0-9]{2}):([0-9]{2})(?:\.[0-9]+)?(Z|[+-][0-9]{2}:[0-9]{2})"
)


def parse_iso(text: str) -> Optional[int]:
    """The moment of a time written with its offset, as events write it (2026-12-19T09:14:07+09:00), in
    milliseconds since 1970, to the second. None when the text is not such a time."""
    m = _ISO.fullmatch(text)
    if m is None:
        return None
    year, month, day, hour, minute, second = (int(m.group(k)) for k in range(1, 7))
    if year < 1:
        return None
    try:
        wall = datetime(year, month, day, hour, minute, second)
    except ValueError:
        return None
    offset = 0
    if m.group(7) != "Z":
        oh, om = int(m.group(7)[1:3]), int(m.group(7)[4:6])
        if oh > 18 or om > 59:
            return None
        offset = (-1 if m.group(7)[0] == "-" else 1) * (oh * 60 + om) * 60000
    return calendar.timegm(wall.timetuple()) * 1000 - offset
