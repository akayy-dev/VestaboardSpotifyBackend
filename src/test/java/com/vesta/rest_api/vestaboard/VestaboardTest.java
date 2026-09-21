package com.vesta.rest_api.vestaboard;

import org.junit.jupiter.api.Test;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.entity.StringEntity;
import org.apache.http.message.BasicStatusLine;
import org.apache.http.HttpVersion;
import org.apache.http.util.EntityUtils;
import com.google.gson.JsonParser;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class VestaboardTest {
    private final CloseableHttpClient client = mock(CloseableHttpClient.class);
    private final Vestaboard board = new Vestaboard("test") {
        @Override protected CloseableHttpClient createClient() { return client; }
    };

    private void respond(int status, String body) throws Exception {
        var response = mock(CloseableHttpResponse.class);
        when(response.getStatusLine()).thenReturn(new BasicStatusLine(HttpVersion.HTTP_1_1, status, "test"));
        when(response.getEntity()).thenReturn(new StringEntity(body));
        when(client.execute(any(HttpUriRequest.class))).thenReturn(response);
    }

    @Test void readsLayoutAndRestoresExactCharacters() throws Exception {
        respond(200, "{\"currentMessage\":{\"layout\":\"[[0,66],[1,2]]\"}}");
        assertEquals("[[0,66],[1,2]]", board.getState());
        assertTrue(board.restoreState("[[0,66],[1,2]]"));
        var requests = org.mockito.ArgumentCaptor.forClass(HttpUriRequest.class);
        verify(client, times(2)).execute(requests.capture());
        String payload = EntityUtils.toString(((HttpPost)requests.getAllValues().get(1)).getEntity());
        assertEquals(JsonParser.parseString("{\"characters\":[[0,66],[1,2]]}"), JsonParser.parseString(payload));
    }

    @Test void rejectsBadHttpStatusAndMalformedLayouts() throws Exception {
        respond(503, "{}");
        assertNull(board.getState());
        assertFalse(board.restoreState("[[0]]"));
        for (String layout : new String[]{"[]", "[[1],[2,3]]", "[[1.5]]", "[[72]]", "[[null]]", "garbage"}) {
            respond(200, "{\"currentMessage\":{\"layout\":" + new com.google.gson.Gson().toJson(layout) + "}}");
            assertNull(board.getState());
            assertFalse(board.restoreState(layout));
        }
    }
}
