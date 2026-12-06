# Project Drishti · Any data. Any domain. One grammar.
#
# Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
# All rights reserved.
#
# PROPRIETARY AND CONFIDENTIAL.
#
# This file is the confidential and proprietary property of Ashutosh Sinha.
# Unauthorised copying, use, modification, distribution or disclosure of this
# file, via any medium, is strictly prohibited except with the express prior
# written permission of the copyright holder.
#
# See the LICENSE file in the root of this repository for the full terms.

"""Describe's trade phrasings, the banking module's (the framework's core/describe.py names no domain):

    TRD BOOK-RATES-2 · click a trade → cash flows + CPTY limits · edit trades beside · new trade in a drawer

``TRD`` with a book, counterparty or legal-entity id is the trades OF that owner; ``click a trade → A + B`` opens the cash flows, the trade's
details, the counterparty or its limits; ``edit trades beside|in the cells`` and ``new trade in a drawer`` give the trades a form. Registered
with core.describe on import (plugin.yaml ``registers:``)."""
from __future__ import annotations

import re
from dataclasses import dataclass

from core import describe
from core.describe import Parsed, Token, _plain

CURRENCIES = ("USD", "EUR", "GBP", "JPY", "CHF", "CAD", "AUD")

ARROW = re.compile(r"\s*(?:→|->|=>|\bshows?\b|\bopens?\b)\s*", re.I)
CLICK = re.compile(r"^(?:click|clicking|pick|picking|select|selecting|tap)\s+(?:on\s+)?(?:a|an|the|one|any)?\s*(?P<row>[\w -]+?)\s*$", re.I)
REFRESH = re.compile(r"^(?:refresh|refreshed|update|reload)(?:\s+every)?\s+(?P<n>\d+)\s*(?P<unit>s|sec|secs|seconds?|m|min|mins|minutes?)?$", re.I)
EDIT = re.compile(r"^(?:edit|change|let people edit)\s+(?:the\s+|a\s+)?(?P<what>[\w -]*?)\s*(?P<how>beside|on the right|aside|in the cells|cells|in the table|inline)$", re.I)
NEW = re.compile(r"^(?:new|add|create)\s+(?:a\s+)?(?P<what>[\w -]*?)\s*(?:in\s+a\s+|as\s+a\s+|in the\s+)?drawer$", re.I)
PLACES = {"expand-row": ("under the row", "under row", "below the row", "in the row", "inline"),
          "detail-below": ("below", "underneath", "at the bottom"),
          "detail-right": ("beside", "on the right", "right", "to the right", "the right column", "in the right column", "aside"),
          "tabs": ("as tabs", "in tabs", "tabs", "tabbed")}
PLACE_WORDS = {"expand-row": "under the clicked row", "detail-below": "below", "detail-right": "in the right column", "tabs": "as tabs"}

# A list a subject's page holds: the kinds whose record is "the trades of" something, and the words for their owner.
TRADE_LISTS = {"portfolio-trades": ("book", "BOOK-"), "counterparty-trades": ("counterparty", "CP-"), "legal-entity-trades": ("legal entity", "LE-"),
               "index-trades": ("index", "IDX-")}
KIND_WORDS = {"trade": "trade", "trades": "trade", "deal": "trade", "deals": "trade", "book": "portfolio-trades", "books": "portfolio-trades",
              "portfolio": "portfolio-trades", "counterparty": "counterparty", "cpty": "counterparty", "curve": "ir-curve", "equity": "equity"}


@dataclass
class Show:
    """Something a click can open: its plain name, the words that name it, and the panel YAML (``child``: under the clicked panel;
    otherwise a panel of the screen that listens)."""
    key: str
    label: str
    words: tuple
    child: bool
    needs_row: str = "trade"


SHOWS = [
    Show("cash-flows", "Cash flows", ("cash flows", "cashflows", "cash-flows", "flows", "payments", "cash flow ladder"), True),
    Show("trade", "The trade's details", ("trade", "trade details", "trade's details", "details", "the trade", "fields", "deal"), True),
    Show("counterparty", "Counterparty", ("cpty", "counterparty", "the counterparty", "cpty details", "counterparty details"), False),
    Show("limits", "Counterparty limits", ("cpty limits", "counterparty limits", "credit limit", "credit limits", "cpty limit", "limit usage",
                                           "limits utilisation", "utilisation"), False),
]
LOOSE = {"limits": "limits", "limit": "limits", "cash": "cash-flows", "flow": "cash-flows", "risk": "limits", "credit": "limits"}



def _place(text: str) -> tuple[str, str]:
    low = text.lower().strip()
    for place, words in PLACES.items():
        for w in sorted(words, key=len, reverse=True):
            if low.endswith(" " + w) or low == w:
                return low[: len(low) - len(w)].strip(), place
    return low, ""


def _show(phrase: str) -> tuple[Show | None, bool]:
    """The show a phrase names, and whether that was a guess (one loose word)."""
    p = re.sub(r"\s+", " ", phrase.lower().strip(" .,"))
    p = re.sub(r"^(?:the|its|their|a|an)\s+", "", p)
    for s in SHOWS:
        if p in s.words or p == s.label.lower():
            return s, False
    for word in p.split():
        if word in LOOSE:
            return next(s for s in SHOWS if s.key == LOOSE[word]), True
    return None, False


def _with_picker(kind: str) -> dict:
    return {"id": "trades", "title": "Trades", "rows": "$.TRADES", "event": "open", "key": "TRADE_ID", "key-label": "Trade", "ref": "COUNTERPARTY",
            "a": "PRODUCT_TYPE", "a-label": "Product", "b": "COUNTERPARTY", "b-label": "Counterparty", "amount": "NOTIONAL",
            "amount-label": "Notional", "date": "MATURITY_DATE", "date-label": "Maturity", "empty": "No trades", "code": "TRD"}


def _child(s: Show) -> dict:
    src = {"pack": "trading", "kind": "trade", "id": "@parent.open.id"}
    if s.key == "cash-flows":
        return {"source": src, "panels": [{"use": "cashflow-ladder@1", "with": {"id": "flows", "title": "Cash flows of ${@parent.open.id}",
                                                                              "rows": "$src.EVENTS", "date": "EVENT_DATE", "type": "EVENT_TYPE", "amount": "AMOUNT"}}]}
    return {"source": src, "panels": [{"use": "field-list@1", "with": {"id": "trade-fields", "title": "Trade ${@parent.open.id}", "rows": "$src"}}]}


def _listeners(s: Show) -> list:
    wait = "Pick a trade to see its counterparty" if s.key == "counterparty" else "Pick a trade to see its counterparty's reference record"
    if s.key == "counterparty":
        return [{"id": "counterparty", "kind": "kv", "title": "Counterparty", "area": "right", "waits": wait,
                 "source": {"pack": "core", "kind": "counterparty", "id": "@trades.open.ref"},
                 "columns": [{"label": "Name", "bind": "$src.NAME"}, {"label": "Rating", "bind": "$src.RATING"},
                             {"label": "Country", "bind": "$src.COUNTRY"}]}]
    return [{"id": "limit", "kind": "kv", "title": "Counterparty reference", "area": "right", "waits": wait,
             "source": {"pack": "core", "kind": "counterparty", "where": "@.COUNTERPARTY_ID == @trades.open.ref", "limit": 1},
             "columns": [{"label": "Counterparty", "bind": "$src[0].COUNTERPARTY_ID"}, {"label": "Name", "bind": "$src[0].NAME"},
                         {"label": "Rating", "bind": "$src[0].RATING"}, {"label": "Country", "bind": "$src[0].COUNTRY"}]}]


def currency_of(record) -> str | None:
    """The notional's currency for Describe's trade form: ``"field"`` when the record's trades carry a CURRENCY, else the record's own
    currency code (CURRENCY, BASE_CURRENCY or CCY), else None (USD)."""
    if not isinstance(record, dict):
        return None
    trades = record.get("TRADES")
    if isinstance(trades, list) and any(isinstance(t, dict) and t.get("CURRENCY") for t in trades[:50]):
        return "field"
    for k in ("CURRENCY", "BASE_CURRENCY", "CCY"):
        v = record.get(k)
        if isinstance(v, str) and re.fullmatch(r"[A-Z]{3}", v):
            return v
    return None




def trade_form(mode: str, new: bool, currency: str | None = None) -> dict:
    """The trades of a book, edited beside (or in the cells) and started in a drawer: Describe's ``edit trades beside`` and ``new trade in
    a drawer``. The counterparty is chosen from the credit limits, and the drawer shows the limit after the trade. The notional is money:
    ``currency`` is ``"field"`` when the trades carry a CURRENCY (the form gets a currency field and the notional is in it), else the
    record's currency code (USD when it has none)."""
    form: dict = {"title": "Edit trade", "key": "trade_id"}
    if mode in ("beside", "cells"):
        form["edit"] = mode
    if new:
        form.update({"new": "drawer", "new-label": "New trade",
                     "steps": [{"id": "who", "label": "Who"}, {"id": "what", "label": "What"}, {"id": "check", "label": "Check"}]})
    form["fields"] = [
        {"id": "trade_id", "label": "Trade", "bind": "TRADE_ID", "readonly": True, "reason": "set by the booking system", "new": False},
        {"id": "counterparty", "label": "Counterparty", "bind": "COUNTERPARTY", "type": "lookup", "required": True, "readonly": True,
         "step": "who" if new else None,
         "options": {"source": {"pack": "core", "kind": "counterparty", "where": "nonblank(@.COUNTERPARTY_ID)"},
                     "value": "COUNTERPARTY_ID", "label": "NAME", "carry": ["RATING", "COUNTRY"]}},
        {"id": "notional", "label": "Notional", "bind": "NOTIONAL", "type": "money",
         "currency": "currency" if currency == "field" else (currency if currency and re.fullmatch(r"[A-Z]{3}", currency) else "USD"),
         "min": 0, "required": True, "fmt": "amount0", "step": "what" if new else None},
        *([{"id": "currency", "label": "Currency", "bind": "CURRENCY", "type": "enum", "options": list(CURRENCIES), "required": True,
             "step": "what" if new else None}] if currency == "field" else []),
        {"id": "maturity_date", "label": "Maturity", "bind": "MATURITY_DATE", "type": "date", "min": "today", "step": "what" if new else None},
        {"id": "comment", "label": "Comment", "bind": "COMMENT", "type": "textarea", "max-length": 500, "step": "check" if new else None},
    ]
    for f in form["fields"]:
        if f.get("step") is None:
            f.pop("step", None)
    form["rules"] = [{"rule": "notional <= 30000000", "severity": "warn", "fields": ["notional"],
                      "message": "Above the desk limit of 30,000,000: a second approver is needed."}]
    if new:
        form["hints"] = [{"label": "PFE limit after this trade", "value": "counterparty.USED + notional", "of": "counterparty.LIMIT", "step": "what"}]
    return form


class TradeVocabulary(describe.Vocabulary):
    words = KIND_WORDS

    def subject(self, clause, head, ident, kind, aliases):
        if not kind and not ident:                                        # a bare id: its prefix says what it is
            if re.match(r"^[A-Z]+-[\w-]+$", head):
                for k, (_, prefix) in TRADE_LISTS.items():
                    if head.upper().startswith(prefix):
                        return (Token(clause, f"Trades of {TRADE_LISTS[k][0]} {head}", "subject", k, unsure=True,
                                      choices=[f"TRD {head}", f"CPTY {head}"], message=f"I read {head} as a {TRADE_LISTS[k][0]}: is that right?"), k, head)
            return None
        if kind == "trade" and ident:                                     # TRD BOOK-...: the trades OF a book, counterparty or legal entity
            for k, (owner, prefix) in TRADE_LISTS.items():
                if ident.upper().startswith(prefix):
                    return Token(clause, f"Trades of {owner} {ident}", "subject", k), k, ident
            if not re.match(r"^(MX|CLY)-\d+$", ident.upper()):
                return (Token(clause, f"Trade {ident}", "subject", "trade", unsure=True, choices=[f"PTRD {ident}", f"CTRD {ident}"],
                              message=f"{ident} does not look like a trade id: did you mean the trades of a book or a counterparty?"), "trade", ident)
        return None

    def clause(self, out: Parsed, clause: str) -> bool:
        e, n = EDIT.match(clause.strip()), NEW.match(clause.strip())
        if e or n:
            if out.kind not in TRADE_LISTS:
                out.tokens.append(Token(clause, clause, "error", message="Editing is offered on the trades of a book here: start with TRD and a book, "
                                                                         "or use Customize › Let people edit this table on any page"))
                return True
            if e:
                out.edit = "cells" if e.group("how").lower() in ("in the cells", "cells", "in the table", "inline") else "beside"
                out.tokens.append(Token(clause, "edit a trade " + ("in the table's cells" if out.edit == "cells" else "in a form beside the table"),
                                        "form", out.edit, message="Saving keeps a draft; sending it to the source arrives in 2.8.0"))
            else:
                out.new = True
                out.tokens.append(Token(clause, "new trade in a guided drawer (who, what, check)", "form", "new"))
            return True
        parts = ARROW.split(clause, maxsplit=1)
        click = CLICK.match(parts[0].strip()) if len(parts) == 2 else None
        if not click:
            if len(parts) == 2 or CLICK.match(clause.strip()):
                out.tokens.append(Token(clause, clause, "error", message=f"I did not understand '{clause}'. Try: click a trade → cash flows"))
                return True
            return False
        row = click.group("row").strip().lower().rstrip("s") or "row"
        if out.kind not in TRADE_LISTS:
            out.tokens.append(Token(clause, clause, "error",
                                    message=f"A {_plain(out.kind) or 'screen'} page has no list of trades to click: start with TRD and a book, e.g. TRD BOOK-RATES-2"))
            return True
        if row not in ("trade", "row", "deal", "line"):
            out.tokens.append(Token(clause, f"click a {row}", "error", message=f"This screen lists trades: say 'click a trade', not '{row}'"))
            return True
        out.row = "trade"
        rest, place = _place(parts[1])
        for phrase in [p for p in re.split(r"\s*(?:\+|,|\band\b|&)\s*", rest) if p.strip()]:
            phrase, own = _place(phrase)
            s, guessed = _show(phrase)
            if s is None:
                out.tokens.append(Token(phrase, phrase, "error", unsure=True, choices=[x.label for x in SHOWS],
                                        message=f"I do not know how to show '{phrase}' for a clicked trade: pick one of the choices"))
                continue
            where = own or place or ("expand-row" if s.key == "cash-flows" else "detail-right")
            if not s.child:
                where = "detail-right"                                   # a listener panel sits in the right column
            out.shows.append((s, where))
            out.tokens.append(Token(phrase, f"click a row → {s.label}" + ("" if where == "detail-right" and not s.child else f" ({PLACE_WORDS[where]})"),
                                    "show", s.key, unsure=guessed, choices=[x.label for x in SHOWS] if guessed else [],
                                    message=f"I read '{phrase}' as {s.label}" if guessed else ""))
        return True

    def wants_record(self, p: Parsed) -> bool:
        return bool(p.edit or p.new) and p.kind in TRADE_LISTS

    def currency_of(self, record):
        return currency_of(record)

    def sutra(self, p: Parsed, line: str, doc: dict, currency):
        if p.kind not in TRADE_LISTS:
            return None
        owner = TRADE_LISTS[p.kind][0]
        doc["title"] = {"pill": f"Trades of {owner}", "id": "$.PORTFOLIO" if p.kind == "portfolio-trades" else "$.id"}
        doc["strip"] = [{"label": "Trades", "bind": "$.TRADE_COUNT", "emphasis": True}, {"label": "Notional", "bind": "$.NOTIONAL", "fmt": "compact"}]
        picker: dict = {"use": "row-picker@1", "with": _with_picker(p.kind)}
        kids, panels = [], []
        for s, where in p.shows:
            if s.child:
                kids.append({"place": where, "waits": f"Pick a trade to see its {s.label.lower()}", **_child(s)})
            elif not any(x.get("id") == s.key or x.get("id") == ("limit" if s.key == "limits" else s.key) for x in panels):
                panels += _listeners(s)
        if kids:
            picker["children"] = kids
        if p.edit or p.new:
            picker["form"] = trade_form(p.edit, p.new, currency)
        doc["panels"] = [picker, *panels, {"use": "data-provenance@1"}]
        return doc


describe.register(TradeVocabulary())
