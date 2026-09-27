#!/usr/bin/env python3
"""Recompute Room's schema identityHash from an exported schema JSON.

Why this exists: this repo is sometimes edited without a local Gradle build,
so a new `app/schemas/.../N.json` may have to be written by hand. Room stores
`identityHash` in `room_master_table` and refuses to open a database whose
hash differs from the compiled one, so a hand-written wrong hash breaks
migration tests. This tool re-implements Room's algorithm (room-compiler
`SchemaIdentityKey` + `getIdKey()` of Entity/FtsEntity/Property/Index/
PrimaryKey/ForeignKey/FtsOptions/DatabaseView) and checks every committed
schema file against its stored hash.

Usage:
  python3 tools/room_schema_hash.py            # verify every committed schema
  python3 tools/room_schema_hash.py FILE.json  # print computed vs stored hash
Exit code 1 if any stored hash disagrees with the recomputed one.

The authoritative check is still the instrumentation suite: Migration1To17Test
opens the migrated database with the real Room build, which rejects a stored
hash that differs from the compiled schema. This script is the fast,
build-free pre-check.
"""
from __future__ import annotations

import hashlib
import json
import sys
from pathlib import Path

SEP = "?:?"
# Stored hashes known not to match, with the reason. 3.json arrived in the initial import with a
# hand-typed hash (...0192837465). Harmless: Room compares only the compiled version's hash and
# rewrites room_master_table after migrating, and Migration3To4 / Migration1To17 pass on CI.
KNOWN_MISMATCH = {"3.json": "hand-typed hash from the initial import; harmless (see comment)"}
SCHEMA_DIR = Path(__file__).resolve().parent.parent / "app/schemas/com.nova.iptv.data.local.NovaDatabase"


class Key:
    def __init__(self) -> None:
        self.sb: list[str] = []

    def append(self, s: str) -> "Key":
        self.sb.append(s + SEP)
        return self

    def append_sorted(self, keys: list[str]) -> "Key":
        # Room: sortedWith { o1.lowercase(ENGLISH).compareTo(o2.lowercase(ENGLISH)) } (stable)
        for k in sorted(keys, key=lambda x: x.lower()):
            self.append(k)
        return self

    def hash(self) -> str:
        return hashlib.md5("".join(self.sb).encode("utf-8")).hexdigest()


def kt_bool(b: bool) -> str:
    return "true" if b else "false"


def kt_list(xs: list) -> str:
    return "[" + ", ".join(str(x) for x in xs) + "]"


def field_key(f: dict) -> str:
    s = f"{f['columnName']}-{f.get('affinity') or 'TEXT'}-{kt_bool(f.get('notNull', False))}"
    if f.get("defaultValue") is not None:
        s += f"-defaultValue={f['defaultValue']}"
    return s


def index_key(i: dict) -> str:
    s = f"{kt_bool(i.get('unique', False))}-{i['name']}-{','.join(i['columnNames'])}"
    if i.get("orders"):
        s += "-" + ",".join(i["orders"])
    return s


def pk_key(pk: dict) -> str:
    # Room 2.x has no PK algorithm; room3 appends it only for non-AUTOINCREMENT algorithms.
    return f"{kt_bool(pk.get('autoGenerate', False))}-{kt_list(pk.get('columnNames', []))}"


def fk_key(fk: dict) -> str:
    return (
        f"{fk['table']}-{','.join(fk['referencedColumns'])}-{','.join(fk['columns'])}"
        f"-{fk['onDelete']}-{fk['onUpdate']}-{kt_bool(fk.get('deferred', False))}"
    )


def fts_options_key(o: dict) -> str:
    k = Key()
    k.append(o.get("tokenizer", ""))
    k.append(", ".join(o.get("tokenizerArgs", [])))
    k.append(o.get("contentTable", "") or "")
    k.append(o.get("languageIdColumnName", "") or "")
    k.append(o.get("matchInfo", ""))
    k.append(", ".join(o.get("notIndexedColumns", [])))
    k.append(", ".join(str(p) for p in o.get("prefixSizes", [])))
    k.append(o.get("preferredOrder", ""))
    return k.hash()


def entity_key(e: dict) -> str:
    k = Key()
    k.append(e["tableName"])
    if "ftsVersion" in e:
        k.append_sorted([field_key(f) for f in e["fields"]])
        k.append(e["ftsVersion"])
        k.append(fts_options_key(e["ftsOptions"]))
        return k.hash()
    k.append(pk_key(e["primaryKey"]))
    k.append_sorted([field_key(f) for f in e["fields"]])
    k.append_sorted([index_key(i) for i in e.get("indices", [])])
    k.append_sorted([fk_key(f) for f in e.get("foreignKeys", [])])
    if e.get("withoutRowId"):
        k.append("1")
    return k.hash()


def view_key(v: dict) -> str:
    return Key().append(v["createSql"]).hash()


def compute(db: dict) -> str:
    k = Key()
    k.append_sorted([entity_key(e) for e in db.get("entities", [])])
    k.append_sorted([view_key(v) for v in db.get("views", [])])
    return k.hash()


def check(path: Path) -> bool:
    db = json.loads(path.read_text(encoding="utf-8"))["database"]
    got, want = compute(db), db["identityHash"]
    ok = got == want
    known = path.name in KNOWN_MISMATCH and not ok
    tag = "OK  " if ok else ("KNOWN" if known else "FAIL")
    print(f"{tag} {path.name}: stored={want} computed={got}")
    return ok or known


def main(argv: list[str]) -> int:
    files = [Path(a) for a in argv] or sorted(SCHEMA_DIR.glob("*.json"), key=lambda p: int(p.stem))
    results = [check(p) for p in files]
    return 0 if all(results) else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
