package org.itsuka.dict.interceptor;

import java.nio.charset.StandardCharsets;

import org.itsuka.dict.cache.LocalCacheManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class DictResponseHandlerTest {

    private final DictResponseHandler handler = new DictResponseHandler(new LocalCacheManager());

    @Test
    void primitiveArraysAreReturnedUnchanged() {
        byte[] json = "{\"openapi\":\"3.1.0\"}".getBytes(StandardCharsets.UTF_8);
        assertSame(json, handler.processDictFields(json));

        int[] numbers = { 1, 2, 3 };
        assertSame(numbers, handler.processDictFields(numbers));
    }

    @Test
    void objectArraysAreStillProcessed() {
        Object[] input = { "a", "b" };
        Object[] result = (Object[]) handler.processDictFields(input);
        assertArrayEquals(input, result);
    }
}
