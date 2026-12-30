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
package com.ash.drishtiplatform.banking.var;

import static org.assertj.core.api.Assertions.assertThat;

import com.ash.drishtiplatform.framework.compute.vector.OrdinalSet;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** The membership hash names who the members are, never where their rows sit in a book. */
@Tag("module")
@Tag("module-banking")
class MemberDigestTest {

    @Test
    void theSameMembersAtOtherPlacesInTheBookGiveOneDigest() {
        String[] book = {"T1", "T2", "T5", "T6"};
        String[] grown = {"T0", "T1", "T2", "T9", "T5", "T6"};             // another desk's rows ahead of and between theirs
        String mine = MemberDigest.of(OrdinalSet.of(2, 3), o -> book[o]);
        assertThat(MemberDigest.of(OrdinalSet.of(4, 5), o -> grown[o])).isEqualTo(mine);
        assertThat(mine).endsWith(":2");
        assertThat(MemberDigest.of(OrdinalSet.of(1, 2), o -> book[o])).as("other members").isNotEqualTo(mine);
        assertThat(MemberDigest.of(OrdinalSet.of(2), o -> book[o])).as("fewer members").isNotEqualTo(mine);
    }
}
