/*
 * Copyright 2026 the original author or authors.
 * <p>
 * Licensed under the Moderne Source Available License (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * https://docs.moderne.io/licensing/moderne-source-available-license
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openrewrite.apache.commons.lang;

import org.openrewrite.java.template.Matcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;

/**
 * Matches a literal width that leaves room for a character and the three dots. `StringUtils.abbreviate(String, int)` throws
 * an `IllegalArgumentException` for a smaller width, which a replacement with `String.substring` would not.
 */
public class AbbreviationWidthMatcher implements Matcher<Expression> {
    @Override
    public boolean matches(Expression expr) {
        return expr instanceof J.Literal &&
               ((J.Literal) expr).getValue() instanceof Integer &&
               (Integer) ((J.Literal) expr).getValue() >= 4;
    }
}
