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
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ReplaceXmlOptionsPutWithSetters extends Recipe {

    private static final String XML_OPTIONS = "org.apache.xmlbeans.XmlOptions";
    private static final MethodMatcher PUT = new MethodMatcher(XML_OPTIONS + " put(..)");

    private static final JavaType STRING = JavaType.ShallowClass.build("java.lang.String");
    private static final JavaType QNAME = JavaType.ShallowClass.build("javax.xml.namespace.QName");
    private static final JavaType MAP = JavaType.ShallowClass.build("java.util.Map");

    /**
     * Keys that 2.x sets with {@code put(KEY)}, mapped to the setter without arguments that sets the same key.
     * Each setter exists in every 2.x release that has the key, and in 5.x.
     */
    private static final Map<String, String> FLAG_SETTERS = new HashMap<>();

    /**
     * Keys that 2.x sets with {@code put(KEY, value)}, mapped to the setter that takes the value and the type of that value.
     */
    private static final Map<String, ValueSetter> VALUE_SETTERS = new HashMap<>();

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

        VALUE_SETTERS.put("SAVE_SYNTHETIC_DOCUMENT_ELEMENT", new ValueSetter("setSaveSyntheticDocumentElement", QNAME));
        VALUE_SETTERS.put("SAVE_PRETTY_PRINT_INDENT", new ValueSetter("setSavePrettyPrintIndent", JavaType.Primitive.Int));
        VALUE_SETTERS.put("SAVE_PRETTY_PRINT_OFFSET", new ValueSetter("setSavePrettyPrintOffset", JavaType.Primitive.Int));
        VALUE_SETTERS.put("SAVE_IMPLICIT_NAMESPACES", new ValueSetter("setSaveImplicitNamespaces", MAP));
        VALUE_SETTERS.put("SAVE_SUGGESTED_PREFIXES", new ValueSetter("setSaveSuggestedPrefixes", MAP));
        VALUE_SETTERS.put("SAVE_FILTER_PROCINST", new ValueSetter("setSaveFilterProcinst", STRING));
        VALUE_SETTERS.put("SAVE_SUBSTITUTE_CHARACTERS", new ValueSetter("setSaveSubstituteCharacters", JavaType.ShallowClass.build("org.apache.xmlbeans.XmlOptionCharEscapeMap")));
        VALUE_SETTERS.put("SAVE_CDATA_LENGTH_THRESHOLD", new ValueSetter("setSaveCDataLengthThreshold", JavaType.Primitive.Int));
        VALUE_SETTERS.put("SAVE_CDATA_ENTITY_COUNT_THRESHOLD", new ValueSetter("setSaveCDataEntityCountThreshold", JavaType.Primitive.Int));
        VALUE_SETTERS.put("LOAD_REPLACE_DOCUMENT_ELEMENT", new ValueSetter("setLoadReplaceDocumentElement", QNAME));
        VALUE_SETTERS.put("LOAD_SUBSTITUTE_NAMESPACES", new ValueSetter("setLoadSubstituteNamespaces", MAP));
        VALUE_SETTERS.put("LOAD_ADDITIONAL_NAMESPACES", new ValueSetter("setLoadAdditionalNamespaces", MAP));
        VALUE_SETTERS.put("LOAD_USE_XMLREADER", new ValueSetter("setLoadUseXMLReader", JavaType.ShallowClass.build("org.xml.sax.XMLReader")));
        VALUE_SETTERS.put("LOAD_ENTITY_BYTES_LIMIT", new ValueSetter("setLoadEntityBytesLimit", JavaType.Primitive.Int));
        VALUE_SETTERS.put("XQUERY_CURRENT_NODE_VAR", new ValueSetter("setXqueryCurrentNodeVar", STRING));
        VALUE_SETTERS.put("XQUERY_VARIABLE_MAP", new ValueSetter("setXqueryVariables", MAP));
        VALUE_SETTERS.put("CHARACTER_ENCODING", new ValueSetter("setCharacterEncoding", STRING));
        VALUE_SETTERS.put("ERROR_LISTENER", new ValueSetter("setErrorListener", JavaType.ShallowClass.build("java.util.Collection")));
        VALUE_SETTERS.put("DOCUMENT_TYPE", new ValueSetter("setDocumentType", JavaType.ShallowClass.build("org.apache.xmlbeans.SchemaType")));
        VALUE_SETTERS.put("DOCUMENT_SOURCE_NAME", new ValueSetter("setDocumentSourceName", STRING));
        VALUE_SETTERS.put("COMPILE_SUBSTITUTE_NAMES", new ValueSetter("setCompileSubstituteNames", MAP));
        VALUE_SETTERS.put("COMPILE_MDEF_NAMESPACES", new ValueSetter("setCompileMdefNamespaces", JavaType.ShallowClass.build("java.util.Set")));
        VALUE_SETTERS.put("ENTITY_RESOLVER", new ValueSetter("setEntityResolver", JavaType.ShallowClass.build("org.xml.sax.EntityResolver")));
        VALUE_SETTERS.put("BASE_URI", new ValueSetter("setBaseURI", JavaType.ShallowClass.build("java.net.URI")));
        VALUE_SETTERS.put("SCHEMA_CODE_PRINTER", new ValueSetter("setSchemaCodePrinter", JavaType.ShallowClass.build("org.apache.xmlbeans.SchemaCodePrinter")));
        VALUE_SETTERS.put("COPY_USE_NEW_SYNC_DOMAIN", new ValueSetter("setCopyUseNewSynchronizationDomain", JavaType.Primitive.Boolean));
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
                if (!PUT.matches(m) || m.getSelect() == null) {
                    return m;
                }
                List<Expression> args = m.getArguments();
                String key = xmlOptionsConstant(args.get(0));
                if (key == null) {
                    return m;
                }
                String call;
                Object[] parameters;
                if (args.size() == 1) {
                    String setter = FLAG_SETTERS.get(key);
                    if (setter == null) {
                        return m;
                    }
                    call = setter + "()";
                    parameters = new Object[]{m.getSelect()};
                } else {
                    ValueSetter setter = VALUE_SETTERS.get(key);
                    if (setter == null || !TypeUtils.isAssignableTo(setter.getParameterType(), args.get(1).getType())) {
                        return m;
                    }
                    call = setter.getName() + "(#{any()})";
                    parameters = new Object[]{m.getSelect(), args.get(1)};
                }

                if (args.get(0) instanceof J.Identifier) {
                    maybeRemoveImport(XML_OPTIONS + "." + key);
                }
                return JavaTemplate.builder("#{any(" + XML_OPTIONS + ")}." + call)
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "xmlbeans-5"))
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), parameters);
            }
        });
    }

    private static @Nullable String xmlOptionsConstant(Expression key) {
        JavaType.Variable field = null;
        if (key instanceof J.FieldAccess) {
            field = ((J.FieldAccess) key).getName().getFieldType();
        } else if (key instanceof J.Identifier) {
            field = ((J.Identifier) key).getFieldType();
        }
        if (field != null && TypeUtils.isOfClassType(field.getOwner(), XML_OPTIONS)) {
            return field.getName();
        }
        return null;
    }

    @Value
    private static class ValueSetter {
        String name;
        JavaType parameterType;
    }
}
