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
package org.openrewrite.apache.commons.csv;

import com.google.errorprone.refaster.annotation.AfterTemplate;
import com.google.errorprone.refaster.annotation.BeforeTemplate;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.DuplicateHeaderMode;
import org.openrewrite.java.template.RecipeDescriptor;

@RecipeDescriptor(
        name = "Use `CSVFormat.getDuplicateHeaderMode()` instead of deprecated `getAllowDuplicateHeaderNames()`",
        description = "Since Commons CSV 1.10.0 `CSVFormat.getAllowDuplicateHeaderNames()` is deprecated in favor of " +
                "`getDuplicateHeaderMode()`. As in the deprecated method, `format.getAllowDuplicateHeaderNames()` becomes " +
                "`format.getDuplicateHeaderMode() == DuplicateHeaderMode.ALLOW_ALL`.")
@SuppressWarnings("deprecation")
public class UseGetDuplicateHeaderMode {
    @BeforeTemplate
    boolean before(CSVFormat format) {
        return format.getAllowDuplicateHeaderNames();
    }

    @AfterTemplate
    boolean after(CSVFormat format) {
        return format.getDuplicateHeaderMode() == DuplicateHeaderMode.ALLOW_ALL;
    }
}
