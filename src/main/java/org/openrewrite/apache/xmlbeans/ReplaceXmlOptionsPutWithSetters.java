/*
 * Copyright 2025 the original author or authors.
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
package org.openrewrite.apache.xmlbeans;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static java.util.Collections.singletonList;
import static org.openrewrite.Tree.randomId;

public class ReplaceXmlOptionsPutWithSetters extends Recipe {

    private static final String XML_OPTIONS = "org.apache.xmlbeans.XmlOptions";
    private static final MethodMatcher PUT = new MethodMatcher(XML_OPTIONS + " put(..)");

    /**
     * Keys that 2.x sets with {@code put(KEY)}, mapped to the setter without arguments that sets the same key.
     * Each setter exists in every 2.x release that has the key, and in 5.x.
     */
    private static final Map<String, String> FLAG_SETTERS = new HashMap<>();

    /**
     * Keys that 2.x sets with {@code put(KEY, value)}, mapped to the setter that takes the value.
     */
    private static final Map<String, String> VALUE_SETTERS = new HashMap<>();

    static {
        FLAG_SETTERS.put("SAVE_NAMESPACES_FIRST", "setSaveNamespacesFirst");
        FLAG_SETTERS.put("SAVE_PRETTY_PRINT", "setSavePrettyPrint");
        FLAG_SETTERS.put("SAVE_AGGRESSIVE_NAMESPACES", "setSaveAggressiveNamespaces");
        FLAG_SETTERS.put("SAVE_USE_DEFAULT_NAMESPACE", "setUseDefaultNamespace");
        FLAG_SETTERS.put("SAVE_USE_OPEN_FRAGMENT", "setSaveUseOpenFrag");
        FLAG_SETTERS.put("SAVE_OUTER", "setSaveOuter");
        FLAG_SETTERS.put("SAVE_INNER", "setSaveInner");
        FLAG_SETTERS.put("SAVE_NO_XML_DECL", "setSaveNoXmlDecl");
        FLAG_SETTERS.put("SAVE_SAX_NO_NSDECLS_IN_ATTRIBUTES", "setSaveSaxNoNSDeclsInAttributes");
        FLAG_SETTERS.put("LOAD_SAVE_CDATA_BOOKMARKS", "setUseCDataBookmarks");
        FLAG_SETTERS.put("LOAD_STRIP_WHITESPACE", "setLoadStripWhitespace");
        FLAG_SETTERS.put("LOAD_STRIP_COMMENTS", "setLoadStripComments");
        FLAG_SETTERS.put("LOAD_STRIP_PROCINSTS", "setLoadStripProcinsts");
        FLAG_SETTERS.put("LOAD_LINE_NUMBERS", "setLoadLineNumbers");
        FLAG_SETTERS.put("LOAD_TRIM_TEXT_BUFFER", "setLoadTrimTextBuffer");
        FLAG_SETTERS.put("LOAD_MESSAGE_DIGEST", "setLoadMessageDigest");
        FLAG_SETTERS.put("LOAD_USE_DEFAULT_RESOLVER", "setLoadUseDefaultResolver");
        FLAG_SETTERS.put("COMPILE_NO_VALIDATION", "setCompileNoValidation");
        FLAG_SETTERS.put("COMPILE_NO_UPA_RULE", "setCompileNoUpaRule");
        FLAG_SETTERS.put("COMPILE_NO_PVR_RULE", "setCompileNoPvrRule");
        FLAG_SETTERS.put("COMPILE_NO_ANNOTATIONS", "setCompileNoAnnotations");
        FLAG_SETTERS.put("COMPILE_DOWNLOAD_URLS", "setCompileDownloadUrls");
        FLAG_SETTERS.put("VALIDATE_ON_SET", "setValidateOnSet");
        FLAG_SETTERS.put("VALIDATE_TREAT_LAX_AS_SKIP", "setValidateTreatLaxAsSkip");
        FLAG_SETTERS.put("VALIDATE_STRICT", "setValidateStrict");
        FLAG_SETTERS.put("UNSYNCHRONIZED", "setUnsynchronized");

        VALUE_SETTERS.put("SAVE_SYNTHETIC_DOCUMENT_ELEMENT", "setSaveSyntheticDocumentElement");
        VALUE_SETTERS.put("SAVE_PRETTY_PRINT_INDENT", "setSavePrettyPrintIndent");
        VALUE_SETTERS.put("SAVE_PRETTY_PRINT_OFFSET", "setSavePrettyPrintOffset");
        VALUE_SETTERS.put("SAVE_IMPLICIT_NAMESPACES", "setSaveImplicitNamespaces");
        VALUE_SETTERS.put("SAVE_SUGGESTED_PREFIXES", "setSaveSuggestedPrefixes");
        VALUE_SETTERS.put("SAVE_FILTER_PROCINST", "setSaveFilterProcinst");
        VALUE_SETTERS.put("SAVE_SUBSTITUTE_CHARACTERS", "setSaveSubstituteCharacters");
        VALUE_SETTERS.put("SAVE_CDATA_LENGTH_THRESHOLD", "setSaveCDataLengthThreshold");
        VALUE_SETTERS.put("SAVE_CDATA_ENTITY_COUNT_THRESHOLD", "setSaveCDataEntityCountThreshold");
        VALUE_SETTERS.put("LOAD_REPLACE_DOCUMENT_ELEMENT", "setLoadReplaceDocumentElement");
        VALUE_SETTERS.put("LOAD_SUBSTITUTE_NAMESPACES", "setLoadSubstituteNamespaces");
        VALUE_SETTERS.put("LOAD_ADDITIONAL_NAMESPACES", "setLoadAdditionalNamespaces");
        VALUE_SETTERS.put("LOAD_USE_XMLREADER", "setLoadUseXMLReader");
        VALUE_SETTERS.put("LOAD_ENTITY_BYTES_LIMIT", "setLoadEntityBytesLimit");
        VALUE_SETTERS.put("XQUERY_CURRENT_NODE_VAR", "setXqueryCurrentNodeVar");
        VALUE_SETTERS.put("XQUERY_VARIABLE_MAP", "setXqueryVariables");
        VALUE_SETTERS.put("CHARACTER_ENCODING", "setCharacterEncoding");
        VALUE_SETTERS.put("ERROR_LISTENER", "setErrorListener");
        VALUE_SETTERS.put("DOCUMENT_TYPE", "setDocumentType");
        VALUE_SETTERS.put("DOCUMENT_SOURCE_NAME", "setDocumentSourceName");
        VALUE_SETTERS.put("COMPILE_SUBSTITUTE_NAMES", "setCompileSubstituteNames");
        VALUE_SETTERS.put("COMPILE_MDEF_NAMESPACES", "setCompileMdefNamespaces");
        VALUE_SETTERS.put("ENTITY_RESOLVER", "setEntityResolver");
        VALUE_SETTERS.put("BASE_URI", "setBaseURI");
        VALUE_SETTERS.put("SCHEMA_CODE_PRINTER", "setSchemaCodePrinter");
        VALUE_SETTERS.put("COPY_USE_NEW_SYNC_DOMAIN", "setCopyUseNewSynchronizationDomain");
    }

    @Getter
    final String displayName = "Replace `XmlOptions.put(..)` with typed setters";

    @Getter
    final String description = "XMLBeans 5 removed `XmlOptions.put(Object)` and `XmlOptions.put(Object, Object)` along with " +
            "the `String` option keys. Replaces each `put` whose key is one of those constants with the typed setter " +
            "that sets the same option, such as `options.put(XmlOptions.SAVE_PRETTY_PRINT)` with " +
            "`options.setSavePrettyPrint()`. The setters exist in XMLBeans 2.x already. " +
            "A `put` with any other key, or with a value the setter does not take, is left alone.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(PUT), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                if (!PUT.matches(m) || m.getMethodType() == null) {
                    return m;
                }
                List<Expression> args = m.getArguments();
                JavaType.Variable key = xmlOptionsConstant(args.get(0));
                if (key == null) {
                    return m;
                }
                String setterName = args.size() == 1 ? FLAG_SETTERS.get(key.getName()) : VALUE_SETTERS.get(key.getName());
                if (setterName == null) {
                    return m;
                }
                JavaType.Method setter = findSetter(m.getMethodType().getDeclaringType(), setterName,
                        args.size() == 1 ? null : args.get(1));
                if (setter == null) {
                    return m;
                }

                if (args.get(0) instanceof J.Identifier) {
                    maybeRemoveImport(XML_OPTIONS + "." + key.getName());
                }
                J.MethodInvocation replaced = m
                        .withName(m.getName().withSimpleName(setterName).withType(setter))
                        .withMethodType(setter);
                if (args.size() == 1) {
                    return replaced.withArguments(singletonList(new J.Empty(randomId(), Space.EMPTY, Markers.EMPTY)));
                }
                List<JRightPadded<Expression>> padded = m.getPadding().getArguments().getPadding().getElements();
                JRightPadded<Expression> value = padded.get(1);
                value = value.withElement(value.getElement().withPrefix(args.get(0).getPrefix()));
                return replaced.getPadding().withArguments(
                        m.getPadding().getArguments().getPadding().withElements(singletonList(value)));
            }
        });
    }

    private static JavaType.@Nullable Variable xmlOptionsConstant(Expression key) {
        JavaType.Variable field = null;
        if (key instanceof J.FieldAccess) {
            field = ((J.FieldAccess) key).getName().getFieldType();
        } else if (key instanceof J.Identifier) {
            field = ((J.Identifier) key).getFieldType();
        }
        if (field != null && TypeUtils.isOfClassType(field.getOwner(), XML_OPTIONS)) {
            return field;
        }
        return null;
    }

    private static JavaType.@Nullable Method findSetter(JavaType.FullyQualified xmlOptions, String name, @Nullable Expression value) {
        for (JavaType.Method candidate : xmlOptions.getMethods()) {
            if (!candidate.getName().equals(name)) {
                continue;
            }
            List<JavaType> parameters = candidate.getParameterTypes();
            if (value == null && parameters.isEmpty()) {
                return candidate;
            }
            if (value != null && parameters.size() == 1 && TypeUtils.isAssignableTo(parameters.get(0), value.getType())) {
                return candidate;
            }
        }
        return null;
    }
}
