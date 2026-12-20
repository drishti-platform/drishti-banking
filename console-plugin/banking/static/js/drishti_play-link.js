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
   or lens has the PLAY word (Drishti Risk and Drishti Trading), it keeps the toolbar's link (beside Backtest › and MR cube ›) pointing at the VaR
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
  /** The toolbar's one link (terminal/var.html): its address follows the scope on screen, read again whenever the link is about to be used. */
  var a = root.querySelector("[data-play-link]");
  if (!a) { return; }
  refresh(a);
  ["mouseenter", "focus", "mousedown", "touchstart"].forEach(function (e) { a.addEventListener(e, function () { refresh(a); }, { passive: true }); });
})();
