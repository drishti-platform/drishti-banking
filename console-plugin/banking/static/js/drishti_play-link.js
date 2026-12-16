/*
 * Project Drishti · Any data. Any domain. One grammar.
 *
 * Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>.
 * All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL.
 *
 * This file is the confidential and proprietary property of Ashutosh Sinha.
 * Unauthorised copying, use, modification, distribution or disclosure of this
 * file, via any medium, is strictly prohibited except with the express prior
 * written permission of the copyright holder.
 *
 * See the LICENSE file in the root of this repository for the full terms.
 */
/* The VaR page's "Playground" link (VAR_GUIDE.md section 3.10): loaded by base.html on the VaR explorer only when the person's edition
   or lens has the PLAY word (Drishti Risk and Drishti Trading), it adds one link to the VaR and ES cards, beside Explain ›, that opens the VaR
   Playground of the scope on screen, on the page's date, with its currency, measure, confidence, horizon, scenario set and lens (read from the page's address when the link is used). */
(function () {
  "use strict";
  var root = document.querySelector("[data-var]");
  if (!root) { return; }
  function refresh(a) {
    var q = new URLSearchParams(window.location.search), out = new URLSearchParams();
    out.set("scope", q.get("scope") || root.dataset.scope || "BANK");
    ["asOf", "ccy", "h", "m", "q", "esq", "set"].forEach(function (k) { if (q.get(k)) { out.set(k, q.get(k)); } });
    a.href = drishti_url("/play?" + out.toString());
  }
  /** One link on each of the VaR and ES cards, beside Explain › (the same control family: underlined, a phone's 44 px target); drawn again whenever the cards are. */
  function place() {
    if (!window.Drishti.vxCardAdd) { return; }
    root.querySelectorAll("[data-vx-tiles] [data-explain-link]").forEach(function (ex) {
      var tile = ex.parentNode;
      if (tile.querySelector("[data-play-link]")) { return; }
      var a = document.createElement("a");
      a.className = "dx-link vx-tile-ex vx-tile-link";
      a.setAttribute("data-play-link", "");
      a.title = "VaR Playground: every figure of this scope worked in a grid with the explanation beside it, and exported as an Excel workbook of real formulas (PLAY VAR)";
      a.textContent = "Playground ›";
      refresh(a);
      ["mouseenter", "focus", "mousedown", "touchstart"].forEach(function (e) { a.addEventListener(e, function () { refresh(a); }, { passive: true }); });
      window.Drishti.vxCardAdd(tile, a, 30);
    });
  }
  place();
  document.addEventListener("drishti:vx-cards", place);
})();
