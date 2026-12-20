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
   or lens has the SMAT word (Drishti Risk and Drishti Trading), it keeps the toolbar's link (beside Backtest › and MR cube ›) pointing at the scenario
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
  /** The toolbar's one link (terminal/var.html): its address follows the scope on screen, read again whenever the link is about to be used. */
  var a = root.querySelector("[data-smat-link]");
  if (!a) { return; }
  refresh(a);
  ["mouseenter", "focus", "mousedown", "touchstart"].forEach(function (e) { a.addEventListener(e, function () { refresh(a); }, { passive: true }); });
})();
