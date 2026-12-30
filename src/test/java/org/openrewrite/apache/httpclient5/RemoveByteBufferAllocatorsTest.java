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
package org.openrewrite.apache.httpclient5;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RemoveByteBufferAllocatorsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
            "httpcore-nio-4"))
          .recipe(new RemoveByteBufferAllocators());
    }

    @DocumentExample
    @Test
    void directAllocator() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.nio.util.DirectByteBufferAllocator;

              import java.nio.ByteBuffer;

              class A {
                  ByteBuffer buffer = DirectByteBufferAllocator.INSTANCE.allocate(1024);
              }
              """,
            """
              import java.nio.ByteBuffer;

              class A {
                  ByteBuffer buffer = ByteBuffer.allocateDirect(1024);
              }
              """
          )
        );
    }

    @Test
    void heapAllocator() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.nio.util.HeapByteBufferAllocator;

              class A {
                  int capacity = new HeapByteBufferAllocator().allocate(1024).capacity();
              }
              """,
            """
              import java.nio.ByteBuffer;

              class A {
                  int capacity = ByteBuffer.allocate(1024).capacity();
              }
              """
          )
        );
    }

    @Test
    void keepsImportOfAllocatorStillInUse() {
        rewriteRun(
          //language=java
          java(
            """
              import org.apache.http.nio.util.HeapByteBufferAllocator;

              import java.nio.ByteBuffer;

              class A {
                  ByteBuffer allocate(HeapByteBufferAllocator allocator, int size) {
                      return allocator.allocate(size);
                  }
              }
              """,
            """
              import org.apache.http.nio.util.HeapByteBufferAllocator;

              import java.nio.ByteBuffer;

              class A {
                  ByteBuffer allocate(HeapByteBufferAllocator allocator, int size) {
                      return ByteBuffer.allocate(size);
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void allocatorOfUnknownKind() {
            rewriteRun(
              //language=java
              java(
                """
                  import org.apache.http.nio.util.ByteBufferAllocator;

                  import java.nio.ByteBuffer;

                  class A {
                      ByteBuffer allocate(ByteBufferAllocator allocator, int size) {
                          return allocator.allocate(size);
                      }
                  }
                  """
              )
            );
        }
    }
}
