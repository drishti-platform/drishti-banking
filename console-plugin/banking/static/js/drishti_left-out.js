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
/* What a risk figure leaves out, in one line beside it (the VaR, exposure and FRTB-SA pages): "12 trades of the date left out: failed in
   pricing". The counts are the server's. A count of zero says nothing; one that was not read (null or absent) says nothing here: the
   figure's Explain says "not read". The line is drawn into the page's own notice element. */
(function () {
  "use strict";
  window.Drishti = window.Drishti || {};
  /** parts: [count, one, many, why]. Returns the sentence, or "" when nothing was counted. */
  function words(parts) {
    return parts.filter(function (p) { return typeof p[0] === "number" && p[0] > 0; }).map(function (p) {
      return p[0].toLocaleString("en-US") + " " + (p[0] === 1 ? p[1] : p[2]) + " left out: " + p[3];
    }).join(" · ");
  }
  /** Fills el with the line and, with a request, the link to how the figure was built (Explain, Inputs & lineage). Returns whether there is a line. */
  function draw(el, parts, request) {
    var text = words(parts), E = window.Drishti.Explain;
    el.textContent = text;
    el.hidden = !text;
    if (text && request && E) {
      el.appendChild(document.createTextNode(" "));
      el.appendChild(E.link(request, { tab: "inputs", text: "How this number was built ›", title: "The inputs of this figure, and what was left out of it" }));
    }
    return !!text;
  }
  /** The parts of a date's risk load: trades whose pricing failed, and rows that could not be used. */
  function load(failed, rejected) {
    return [[failed, "trade of the date", "trades of the date", "failed in pricing"], [rejected, "row of the date", "rows of the date", "could not be used"]];
  }
  window.Drishti.leftOut = { draw: draw, load: load };
}());
