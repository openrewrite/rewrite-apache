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
package org.openrewrite.apache.httpclient3.table;

import com.fasterxml.jackson.annotation.JsonIgnoreType;
import lombok.Value;
import org.openrewrite.Column;
import org.openrewrite.DataTable;
import org.openrewrite.Recipe;

@JsonIgnoreType
public class CommonsHttpClient3Unmigrated extends DataTable<CommonsHttpClient3Unmigrated.Row> {

    public CommonsHttpClient3Unmigrated(Recipe recipe) {
        super(recipe,
                "Commons HttpClient 3.x usage left unmigrated",
                "Source files that use Commons HttpClient 3.x in a way the migration to HttpClient 4.5.x does not cover, " +
                        "with each reason. Such a file is left on 3.x as a whole.");
    }

    @Value
    public static class Row {
        @Column(displayName = "Source path",
                description = "The source file that is left on Commons HttpClient 3.x.")
        String sourcePath;

        @Column(displayName = "Reason",
                description = "What the file does that the migration does not cover.")
        String reason;
    }
}
