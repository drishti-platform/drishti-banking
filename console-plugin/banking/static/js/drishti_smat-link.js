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
/* The VaR page's "Scenario matrix" link (VAR_GUIDE.md section 3.9): loaded by base.html on the VaR explorer only when the person's edition
   or lens has the SMAT word (Drishti Risk and Drishti Trading), it adds one link to the VaR and ES cards, beside Explain ›, that opens the scenario
   matrix of the scope on screen (the explorer moves between scopes in place: the link follows the page's address, read when it is used). */
(function () {
  "use strict";
  var root = document.querySelector("[data-var]");
  if (!root) { return; }
  function scope() {
    var q = new URLSearchParams(window.location.search);
    var s = q.get("scope") || root.dataset.scope || "BANK";
    return s.replace(/^POS:/, "").replace(/^TRD:/, "");
  }
  function refresh(a) {
    var q = new URLSearchParams(window.location.search);
    a.href = drishti_url("/smat?id=" + encodeURIComponent(scope()) + (q.get("ccy") ? "&ccy=" + encodeURIComponent(q.get("ccy")) : ""));
  }
  /** One link on each of the VaR and ES cards, beside Explain › (the same control family: underlined, a phone's 44 px target); drawn again whenever the cards are. */
  function place() {
    if (!window.Drishti.vxCardAdd) { return; }
    root.querySelectorAll("[data-vx-tiles] [data-explain-link]").forEach(function (ex) {
      var tile = ex.parentNode;
      if (tile.querySelector("[data-smat-link]")) { return; }
      var a = document.createElement("a");
      a.className = "dx-link vx-tile-ex vx-tile-link";
      a.setAttribute("data-smat-link", "");
      a.title = "Scenario matrix: this scope's scenario P&L by scenario day across the last 20 business dates, with each date's VaR and ES tail (SMAT)";
      a.textContent = "Scenario matrix ›";
      refresh(a);
      ["mouseenter", "focus", "mousedown", "touchstart"].forEach(function (e) { a.addEventListener(e, function () { refresh(a); }, { passive: true }); });
      window.Drishti.vxCardAdd(tile, a, 40);
    });
  }
  place();
  document.addEventListener("drishti:vx-cards", place);
})();
