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
import org.apache.commons.csv.CSVParser;
import org.openrewrite.java.template.RecipeDescriptor;

import java.io.IOException;
import java.io.Reader;

@RecipeDescriptor(
        name = "Use `CSVParser.builder()` instead of deprecated `CSVParser` constructors",
        description = "The public `CSVParser` constructors are deprecated since Commons CSV 1.13.0 in favor of `CSVParser.builder()`.")
@SuppressWarnings("deprecation")
public class UseCSVParserBuilder {

    @RecipeDescriptor(
            name = "Replace `new CSVParser(Reader, CSVFormat)` with `CSVParser.builder()`",
            description = "`new CSVParser(reader, format)` becomes `CSVParser.builder().setReader(reader).setFormat(format).get()`.")
    public static class ReaderAndFormat {
        @BeforeTemplate
        CSVParser before(Reader reader, CSVFormat format) throws IOException {
            return new CSVParser(reader, format);
        }

        @AfterTemplate
        CSVParser after(Reader reader, CSVFormat format) throws IOException {
            return CSVParser.builder().setReader(reader).setFormat(format).get();
        }
    }

    @RecipeDescriptor(
            name = "Replace `new CSVParser(Reader, CSVFormat, long, long)` with `CSVParser.builder()`",
            description = "`new CSVParser(reader, format, characterOffset, recordNumber)` becomes `CSVParser.builder()` " +
                    "with `setCharacterOffset(characterOffset)` and `setRecordNumber(recordNumber)`.")
    public static class ReaderFormatOffsetAndRecordNumber {
        @BeforeTemplate
        CSVParser before(Reader reader, CSVFormat format, long characterOffset, long recordNumber) throws IOException {
            return new CSVParser(reader, format, characterOffset, recordNumber);
        }

        @AfterTemplate
        CSVParser after(Reader reader, CSVFormat format, long characterOffset, long recordNumber) throws IOException {
            return CSVParser.builder().setReader(reader).setFormat(format).setCharacterOffset(characterOffset).setRecordNumber(recordNumber).get();
        }
    }
}
