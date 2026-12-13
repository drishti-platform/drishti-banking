<!--
  Project Drishti · Any data. Any domain. One grammar.

  Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
  All rights reserved.

  PROPRIETARY AND CONFIDENTIAL.

  This file is the confidential and proprietary property of Ashutosh Sinha.
  Unauthorised copying, use, modification, distribution or disclosure of this
  file, via any medium, is strictly prohibited except with the express prior
  written permission of the copyright holder.

  See the LICENSE file in the root of this repository for the full terms.
-->
# Bring your extract: from a CSV to the JSON Lines kinds

Most systems export a CSV. Drishti loads **JSON Lines** in the shape of a kind's data contract. This guide is the step in between: turning your extract into that shape. Drishti ships no converter for a bank's extract (every bank's columns differ), so the conversion is a small script of your own; this page says what it has to do. Every column name, value and file name below is made up for the example.

Read first: [Trading and bank data](BANK_DATA_GUIDE.md) (what a bank sends each day), and the page of the kind you are loading under `modules/banking/docs/bring-your-data/` (its fields, a sample and how to load).

## 1. The target

For each kind there is one page in [Bring your data](../docs/bring-your-data/README.md). It lists the kind's fields: the `UPPER_SNAKE` name, the type (`id`, `text`, `date`, `amount`, `rate`, `integer`, `timestamp`, `record`), and whether to send it (`required` or `optional`). The field list on that page is generated from the data contract, which is the one home of every field; this guide never repeats it.

A file is one JSON object per line, UTF-8, plain or `.gz`, named `<kind>.<business-date>.jsonl[.gz]`, for example `desk-pnl.2026-11-27.jsonl.gz`.

## 2. The mapping table

Write down, once, which of your columns feeds which field. A made-up extract of a desk's daily P&L:

```csv
desk_code,trade_day,entity,realised_pl,hypo_pl,fees,ccy
COMM,27/11/2026,NY,1250000.50,-48000,1200,USD
RATES,27/11/2026,NY,"(310,000.00)",52000,800,USD
```

| Your column | Kind field (`desk-pnl`) | What you do |
|---|---|---|
| `desk_code` | `DESK_ID` | add the prefix the contract's id uses (`DESK-COMM`) |
| `trade_day` | `BUSINESS_DATE` | read as day/month/year, write `2026-11-27` |
| `entity` | `LEGAL_ENTITY` | map to the legal-entity id you loaded (`LE-NY`) |
| `realised_pl` | `ACTUAL_PNL` | a number: no thousands separators, brackets mean negative |
| `hypo_pl` | `HYPOTHETICAL_PNL` | a number |
| `fees` | `FEES_AND_COMMISSIONS` | a number |
| `ccy` | `CURRENCY` | the three-letter code, upper case |
| (none) | `DESK_PNL_ID` | built from the key rule on the kind's page: `DPNL-<DESK_ID>-<BUSINESS_DATE>` |
| (none) | `SOURCE` | a constant that names the system the file came from |
| (none) | `AS_OF` | the time the extract was produced, UTC, `2026-11-27T22:00:00Z` |

A required field with no source column is made from a constant or a rule, never left out. A column that matches no field is not sent.

## 3. The rules of the conversion

| Type | Write |
|---|---|
| `id` | text, exactly as other kinds name it (a trade id that other files carry must be the same text) |
| `text` | a JSON string; empty means leave the key out |
| `date` | `YYYY-MM-DD` |
| `timestamp` | ISO 8601 in UTC, `2026-11-27T22:00:00Z` |
| `amount`, `rate`, `integer` | a JSON **number**, not a string: no thousands separators, a dot for the decimal point, a minus sign for a negative |
| a missing optional value | leave the key out (do not write `""`, `"N/A"` or `0`) |

Keep the key of the kind unique within a business date; a repeated key is a rejected row. Keep a code's spelling stable from day to day, because a join (a trade to its netting set, a position to its desk) is on the text.

## 4. A converter

A script of your own, in any language. In Python (standard library only):

```python
import csv, gzip, json, datetime as dt

def number(s):                      # "(310,000.00)" -> -310000.0
    s = s.strip().replace(",", "")
    return -float(s[1:-1]) if s.startswith("(") else float(s)

out = "desk-pnl.2026-11-27.jsonl.gz"
with open("extract.csv", newline="", encoding="utf-8") as f, gzip.open(out, "wt", encoding="utf-8") as g:
    for r in csv.DictReader(f):
        day = dt.datetime.strptime(r["trade_day"], "%d/%m/%Y").date().isoformat()
        desk = "DESK-" + r["desk_code"].strip().upper()
        row = {"DESK_PNL_ID": f"DPNL-{desk}-{day}", "BUSINESS_DATE": day, "DESK_ID": desk, "LEGAL_ENTITY": "LE-" + r["entity"].strip().upper(),
               "ACTUAL_PNL": number(r["realised_pl"]), "HYPOTHETICAL_PNL": number(r["hypo_pl"]),
               "CURRENCY": r["ccy"].strip().upper(), "SOURCE": "my-finance-system", "AS_OF": day + "T22:00:00Z"}
        if r.get("fees", "").strip():
            row["FEES_AND_COMMISSIONS"] = number(r["fees"])
        g.write(json.dumps(row) + "\n")
```

The script is yours and stays on your machine; do not commit a bank's extract, its column names or its script to a shared repository.

## 5. Check, then load

1. Look at the first line of the output against the sample on the kind's page.
2. Check it against the contract before it goes to the server: `python3.13 tools/drishti.py dataload ready --file <file> --table <kind> --mode replace --check` (the kind's page, section 4b).
3. Load it the way the kind's page says: the data inbox with its `.ready` marker, the Upload screen, or a script into the lake.
4. Read the rejected-row reasons (the kind's page, the errors in words): *not JSON*, a missing required field, a repeated key, a value of the wrong type. Fix the converter, not the file by hand, and load again; the date is replaced, never doubled.

Load the reference kinds a file points to first (a master agreement before its CSA, the risk-factor dictionary before sensitivities, the scenario set before P&L vectors); each kind's page names what it needs.
