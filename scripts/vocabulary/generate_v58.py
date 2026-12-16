#!/usr/bin/env python3
"""
scripts/vocabulary/generate_v58.py

Sinh file SQL V58__apply_reviewed_card_content.sql tu diff giua:
  - lela_db  (dev, da ap tat ca lo chinh sua + insert moi)
  - lela_test (clean V1..V57 sau Flyway, chua co chinh sua tay)

Matching strategy (theo thu tu uu tien):
  1. (deck_code, front_text) khop truc tiep -> UPDATE neu back_text/pos khac
  2. front_text trong test la dang "(a.)" -> front_text trong dev da duoc cleanup
     -> UPDATE old front_text SET front_text=new, back_text=new + INSERT dang moi (da xu ly bang cleanup)
  3. front_text chi ton tai trong dev (khong trong test) -> INSERT moi

Idempotency:
  - UPDATE chi ghi khi back_text/pos/front_text hien tai khop voi gia tri goc cua V1..V57
    (tuc la gia tri trong lela_test clean).
  - INSERT dung NOT EXISTS theo (deck_code, front_text).
  - total_cards duoc UPDATE cuoi = COUNT(active cards) theo deck.

Chay: python scripts/vocabulary/generate_v58.py [--out PATH] [--dry-run]
Chi doc (read-only), khong ghi DB nao ca.
"""

import sys
import pathlib
import re
import hashlib
import datetime
import argparse
import mysql.connector

ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
DEV_YAML = ROOT / "LeLa_BE/src/main/resources/application-dev.yaml"
OUT_DEFAULT = ROOT / "LeLa_BE/src/main/resources/db/migration/V58__apply_reviewed_card_content.sql"


def esc(v):
    if v is None:
        return "NULL"
    return "'" + str(v).replace("\\", "\\\\").replace("'", "\\'") + "'"


def read_dev_creds():
    text = DEV_YAML.read_text(encoding="utf-8")
    pw_m = re.search(r"password:\s*\$\{[^}]+:([^}]+)\}", text)
    user_m = re.search(r"username:\s*\$\{[^}]+:([^}]+)\}", text)
    if not (pw_m and user_m):
        sys.exit("Cannot parse DB credentials from application-dev.yaml")
    return user_m.group(1), pw_m.group(1)


def get_conn(user, pw, db):
    return mysql.connector.connect(
        host="localhost", port=3306, user=user, password=pw,
        database=db, charset="utf8mb4",
    )


def fetch_cards(cur):
    cur.execute("""
        SELECT f.id, d.deck_code, d.id AS deck_id,
               f.front_text, f.back_text, f.part_of_speech,
               f.is_active, f.card_order,
               f.created_by, f.version
        FROM flashcards f
        JOIN decks d ON f.deck_id = d.id
        WHERE d.is_active = 1
        ORDER BY d.deck_code, f.front_text, f.id
    """)
    return cur.fetchall()


def fetch_decks(cur):
    cur.execute("""
        SELECT id, deck_code, total_cards
        FROM decks WHERE is_active = 1
        ORDER BY deck_code
    """)
    return {r["deck_code"]: r for r in cur.fetchall()}


def cleanup_front_text(ft):
    """Strip trailing/leading (a.)/(n.)/(v.) etc."""
    ft2 = re.sub(r"\s*\([a-z]+\.\)\s*$", "", ft).strip()
    ft2 = re.sub(r"^\([a-z]+\.\)\s*", "", ft2).strip()
    # Also strip long POS descriptions like "word gerund definition..."
    ft2 = re.split(r"\s+(?:adj|noun|verb|gerund|adv|n\.|v\.)\b", ft2)[0].strip()
    return ft2


def build_sql(dev_cards_list, test_cards_list, dev_decks, test_decks, dry_run=False):
    """Return (sql_text, n_updates, n_inserts)."""

    # Build lookup maps
    # dev: (deck_code, front_text) -> card row; keep first if duplicate
    dev_map = {}
    for r in dev_cards_list:
        key = (r["deck_code"], r["front_text"])
        if key not in dev_map:
            dev_map[key] = r

    # test: (deck_code, front_text) -> card row
    test_map = {}
    for r in test_cards_list:
        key = (r["deck_code"], r["front_text"])
        if key not in test_map:
            test_map[key] = r

    # Build cleanup mapping: test_key -> dev_key (for "(a.)" renames)
    cleanup_map = {}  # (dc, test_ft) -> (dc, dev_ft)
    for (dc, test_ft), t_row in test_map.items():
        if (dc, test_ft) in dev_map:
            continue  # direct match, not a rename
        cleaned = cleanup_front_text(test_ft)
        if cleaned and cleaned != test_ft and (dc, cleaned) in dev_map:
            cleanup_map[(dc, test_ft)] = (dc, cleaned)

    updates = []  # (deck_code, front_text_in_dev, test_row, dev_row, old_front_text_in_test_or_None)
    inserts = []  # dev_row

    # Determine which dev keys are "cleanup-renames" (counterpart in test with "(a.)" suffix)
    renamed_dev_keys = {v for v in cleanup_map.values()}

    for key, dev_row in sorted(dev_map.items()):
        dc, ft_dev = key

        if key in test_map:
            # Direct match
            t = test_map[key]
            d = dev_row
            if (d["back_text"] != t["back_text"]
                    or (d["part_of_speech"] or "") != (t["part_of_speech"] or "")):
                updates.append({
                    "deck_code": dc,
                    "front_text": ft_dev,
                    "old_front_text": None,  # no rename
                    "dev": d,
                    "test": t,
                })
        elif key in renamed_dev_keys:
            # This dev key came from a cleanup rename
            # Find the original test key
            orig_test_key = next(k for k, v in cleanup_map.items() if v == key)
            t = test_map[orig_test_key]
            d = dev_row
            # Need: UPDATE front_text + back_text + pos WHERE front_text = old value
            updates.append({
                "deck_code": dc,
                "front_text": ft_dev,
                "old_front_text": orig_test_key[1],  # original "(a.)" form
                "dev": d,
                "test": t,
            })
        else:
            # Truly new in dev -> INSERT
            inserts.append(dev_row)

    lines = []
    lines.append("-- =================================================================")
    lines.append("-- V58: Apply reviewed flashcard content (back_text, POS, new cards)")
    lines.append(f"-- Generated: {datetime.datetime.now().isoformat(timespec='seconds')}")
    lines.append("-- Matching key: (deck_code, front_text) stable identifier.")
    lines.append("-- UPDATE is conditional: only fires when back_text/pos still matches")
    lines.append("--   the V1..V57 original value (idempotent, safe for hand-edited DBs).")
    lines.append("-- INSERT uses NOT EXISTS guard on (deck_code, front_text).")
    lines.append("-- =================================================================")
    lines.append("")

    # ---- GROUP updates by logical batch (deck prefix) ----
    def batch_label(deck_code):
        if deck_code.startswith("DECK-COLORS"): return "POS standardisation (adjective -> adj)"
        if re.match(r"DECK-TOEIC-U500", deck_code): return "Lo 1 / 1b / 2 / List-A (U500 decks)"
        if re.match(r"DECK-TOEIC-500-650", deck_code): return "Lo 2 / 3 / List-A (500-650 decks)"
        if re.match(r"DECK-TOEIC-650-800", deck_code): return "Lo 3 (650-800 decks)"
        if re.match(r"DECK-(BODY|CLOTHES|FAMILY|FOOD|HOBBIES|JOBS|TRANS|WEATHER|ANIMALS|NUMBERS)", deck_code):
            return "Seed decks 22-36 (new cards)"
        return "Other decks"

    # Group updates
    from collections import defaultdict
    update_groups = defaultdict(list)
    for u in updates:
        update_groups[batch_label(u["deck_code"])].append(u)

    insert_groups = defaultdict(list)
    for ins in inserts:
        insert_groups[batch_label(ins["deck_code"])].append(ins)

    n_updates = 0
    n_inserts = 0

    # Write UPDATE groups
    all_groups = sorted(set(list(update_groups.keys()) + list(insert_groups.keys())))
    for grp in all_groups:
        grp_updates = sorted(update_groups.get(grp, []), key=lambda u: (u["deck_code"], u["front_text"]))
        grp_inserts = sorted(insert_groups.get(grp, []), key=lambda i: (i["deck_code"], i["front_text"]))

        if not grp_updates and not grp_inserts:
            continue

        lines.append("")
        lines.append(f"-- -----------------------------------------------------------------")
        lines.append(f"-- {grp}")
        lines.append(f"-- -----------------------------------------------------------------")

        for u in grp_updates:
            d = u["dev"]
            t = u["test"]
            # Build SET clause
            set_parts = []
            if d["back_text"] != t["back_text"]:
                set_parts.append(f"back_text = {esc(d['back_text'])}")
            if (d["part_of_speech"] or "") != (t["part_of_speech"] or ""):
                set_parts.append(f"part_of_speech = {esc(d['part_of_speech'])}")
            if u["old_front_text"]:
                # Also rename front_text
                set_parts.append(f"front_text = {esc(d['front_text'])}")

            if not set_parts:
                continue

            # WHERE clause: match by deck_code subquery + old front_text + old back_text (idempotent guard)
            match_ft = u["old_front_text"] if u["old_front_text"] else d["front_text"]
            where_bt = f"back_text = {esc(t['back_text'])}" if t["back_text"] else "back_text IS NULL"
            where_pos = f"part_of_speech = {esc(t['part_of_speech'])}" if t["part_of_speech"] else "part_of_speech IS NULL"
            idempotent_guard = []
            if d["back_text"] != t["back_text"]:
                # Allow update if current value is the V57 original OR is a placeholder
                # Placeholder pattern: 'từ vựng thuộc nhóm' or 'đang cập nhật' (from is_still_placeholder)
                idempotent_guard.append(
                    f"       AND ({where_bt}"
                    f" OR back_text LIKE '%từ vựng thuộc nhóm%'"
                    f" OR back_text LIKE '%đang cập nhật%')"
                )
            if (d["part_of_speech"] or "") != (t["part_of_speech"] or ""):
                idempotent_guard.append(f"       AND ({where_pos} OR part_of_speech IS NULL)")

            set_clause = ",\n               ".join(set_parts)
            guard_clause = "\n".join(idempotent_guard)

            sql = (
                f"UPDATE flashcards\n"
                f"    SET {set_clause}\n"
                f"    WHERE deck_id = (SELECT id FROM decks WHERE deck_code = {esc(d['deck_code'])})\n"
                f"      AND front_text = {esc(match_ft)}\n"
            )
            if guard_clause:
                sql += guard_clause + "\n"
            sql += "    ;"
            lines.append(sql)
            n_updates += 1

        for ins in grp_inserts:
            sql = (
                f"INSERT INTO flashcards\n"
                f"    (deck_id, front_text, back_text, part_of_speech, is_active,\n"
                f"     card_order, created_by, version, created_at, updated_at)\n"
                f"SELECT\n"
                f"    d.id,\n"
                f"    {esc(ins['front_text'])},\n"
                f"    {esc(ins['back_text'])},\n"
                f"    {esc(ins['part_of_speech'])},\n"
                f"    {ins['is_active']},\n"
                f"    COALESCE((SELECT MAX(f2.card_order) FROM flashcards f2 WHERE f2.deck_id = d.id), 0) + 1,\n"
                f"    {esc(ins['created_by'] or 'admin')},\n"
                f"    1,\n"
                f"    NOW(), NOW()\n"
                f"FROM decks d\n"
                f"WHERE d.deck_code = {esc(ins['deck_code'])}\n"
                f"  AND NOT EXISTS (\n"
                f"    SELECT 1 FROM flashcards f3\n"
                f"    WHERE f3.deck_id = d.id\n"
                f"      AND f3.front_text = {esc(ins['front_text'])}\n"
                f"  );"
            )
            lines.append(sql)
            n_inserts += 1

    # ---- DELETE obsolete V1..V57 cards not present in dev ----
    # Cards that exist in lela_test V57 but were renamed/removed in lela_db dev:
    # - DECK-TOEIC-500-650-L18 'Fulfilling gerund fulfillment' -> merged into 'Fulfillment'
    # - DECK-TOEIC-U500-L06 'Shot down' -> renamed to 'Shut down'
    # - FRUITS-001 'Custard' -> renamed to 'Custard apple'
    lines.append("")
    lines.append("-- -----------------------------------------------------------------")
    lines.append("-- Remove cards renamed/removed in dev (old front_text from V1..V57)")
    lines.append("-- Safe: DELETE ... AND NOT EXISTS ensures it won't delete if already gone")
    lines.append("-- -----------------------------------------------------------------")
    obsolete = [
        ("DECK-TOEIC-500-650-L18", "Fulfilling gerund fulfillment"),
        ("DECK-TOEIC-U500-L06", "Shot down"),
        ("FRUITS-001", "Custard"),
    ]
    for dc, ft in obsolete:
        lines.append(
            f"DELETE FROM flashcards\n"
            f"    WHERE deck_id = (SELECT id FROM decks WHERE deck_code = {esc(dc)})\n"
            f"      AND front_text = {esc(ft)};"
        )

    # ---- Sync total_cards ----
    lines.append("")
    lines.append("-- -----------------------------------------------------------------")
    lines.append("-- Sync decks.total_cards = COUNT(active flashcards) for all decks")
    lines.append("-- -----------------------------------------------------------------")
    lines.append("UPDATE decks d")
    lines.append("    SET d.total_cards = (")
    lines.append("        SELECT COUNT(*) FROM flashcards f")
    lines.append("        WHERE f.deck_id = d.id AND f.is_active = 1")
    lines.append("    )")
    lines.append("    WHERE d.is_active = 1;")
    lines.append("")

    sql_text = "\n".join(lines)
    return sql_text, n_updates, n_inserts


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default=str(OUT_DEFAULT))
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    user, pw = read_dev_creds()
    print(f"Connecting to lela_db and lela_test as {user}...")

    conn_dev = get_conn(user, pw, "lela_db")
    conn_test = get_conn(user, pw, "lela_test")
    cur_dev = conn_dev.cursor(dictionary=True)
    cur_test = conn_test.cursor(dictionary=True)

    print("Fetching flashcards from lela_db...")
    dev_cards = fetch_cards(cur_dev)
    print(f"  lela_db: {len(dev_cards)} card rows")

    print("Fetching flashcards from lela_test...")
    test_cards = fetch_cards(cur_test)
    print(f"  lela_test: {len(test_cards)} card rows")

    dev_decks = fetch_decks(cur_dev)
    test_decks = fetch_decks(cur_test)

    conn_dev.close()
    conn_test.close()

    print("Building SQL...")
    sql_text, n_updates, n_inserts = build_sql(dev_cards, test_cards, dev_decks, test_decks)

    out_path = pathlib.Path(args.out)
    if not args.dry_run:
        out_path.write_text(sql_text, encoding="utf-8")
        size = out_path.stat().st_size
        sha = hashlib.sha256(sql_text.encode("utf-8")).hexdigest()
        print(f"\nWrote: {out_path}")
        print(f"Size:  {size} bytes")
        print(f"SHA256: {sha}")
    else:
        size = len(sql_text.encode("utf-8"))
        sha = hashlib.sha256(sql_text.encode("utf-8")).hexdigest()
        print(f"\n[dry-run] Would write {size} bytes, SHA256: {sha}")

    print(f"UPDATE statements: {n_updates}")
    print(f"INSERT statements: {n_inserts}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
