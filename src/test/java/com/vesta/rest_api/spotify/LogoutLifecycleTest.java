package com.vesta.rest_api.spotify;

import com.vesta.rest_api.routes.StateBroadcastService;
import org.junit.jupiter.api.Test;
import se.michaelthelin.spotify.SpotifyApi;
import se.michaelthelin.spotify.model_objects.credentials.AuthorizationCodeCredentials;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LogoutLifecycleTest {
    private final SpotifyApi api = mock(SpotifyApi.class, RETURNS_DEEP_STUBS);
    private final SpotifyState board = mock(SpotifyState.class);
    private final SpotifyIntegration integration = new SpotifyIntegration(api, board, mock(StateBroadcastService.class));

    private void authorize() throws Exception {
        when(api.authorizationCode("code").build().execute()).thenReturn(
                new AuthorizationCodeCredentials.Builder().setAccessToken("access").setRefreshToken("refresh").build());
        when(board.getState()).thenReturn("[[0,66]]");
    }

    @Test void captureBeforeUpdatesAndRestoreOnce() throws Exception {
        authorize();
        assertTrue(integration.useAuthToken("code"));
        assertTrue(integration.useAuthToken("code"));
        var order = inOrder(board);
        order.verify(board).getState();
        order.verify(board, times(2)).setisConnected(true);
        verify(board, times(1)).getState();
        when(board.restoreState("[[0,66]]")).thenReturn(true);
        assertTrue(integration.logout());
        assertFalse(integration.isAuthenticated());
        assertTrue(integration.logout());
        verify(board, times(1)).restoreState("[[0,66]]");
        verify(api, atLeastOnce()).setAccessToken(null);
        verify(api, atLeastOnce()).setRefreshToken(null);
    }

    @Test void failedCapturePreventsTakeover() throws Exception {
        authorize();
        when(board.getState()).thenReturn(null);
        assertFalse(integration.useAuthToken("code"));
        assertFalse(integration.isConnected());
        verify(board, never()).setisConnected(true);
        verify(board, never()).setCurrentSong(any());
        integration.logout();
        verify(board, never()).restoreState(any());
    }

    @Test void restorationFailureRetainsSnapshotForRetry() throws Exception {
        authorize();
        integration.useAuthToken("code");
        when(board.restoreState("[[0,66]]")).thenThrow(new IllegalStateException("offline")).thenReturn(true);
        assertFalse(integration.logout());
        assertFalse(integration.isAuthenticated());
        assertTrue(integration.logout());
        verify(board, times(2)).restoreState("[[0,66]]");
    }

    @Test void nextTakeoverCapturesFreshSnapshot() throws Exception {
        authorize();
        when(board.getState()).thenReturn("[[0,66]]", "[[1,67]]");
        when(board.restoreState(anyString())).thenReturn(true);
        integration.useAuthToken("code");
        integration.logout();
        integration.useAuthToken("code");
        integration.logout();
        verify(board).restoreState("[[0,66]]");
        verify(board).restoreState("[[1,67]]");
    }

    @Test void pendingWriteCancelledAndSameSongCanPlayOnReconnect() throws Exception {
        SpotifyState state = spy(new SpotifyState("test"));
        doReturn(null).when(state).sendRaw(anyString());
        Song song = new Song("Title", "Artist", "");
        synchronized (state) {
            state.setisConnected(true);
            state.setCurrentSong(song);
            state.setisConnected(false);
        }
        Thread.sleep(200);
        verify(state, never()).sendRaw(anyString());
        state.setisConnected(true);
        state.setCurrentSong(song);
        verify(state, timeout(2000)).sendRaw(anyString());
        state.setisConnected(false);
    }

    @Test void disconnectWaitsForRunningBoardWrite() throws Exception {
        SpotifyState state = spy(new SpotifyState("test"));
        CountDownLatch writing = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(call -> { writing.countDown(); assertTrue(release.await(3, TimeUnit.SECONDS)); return null; })
                .when(state).sendRaw(anyString());
        state.setisConnected(true);
        state.setCurrentSong(new Song("Title", "Artist", ""));
        assertTrue(writing.await(2, TimeUnit.SECONDS));
        try (var executor = Executors.newSingleThreadExecutor()) {
            var stopped = executor.submit(() -> state.setisConnected(false));
            try {
                assertThrows(java.util.concurrent.TimeoutException.class, () -> stopped.get(100, TimeUnit.MILLISECONDS));
            } finally { release.countDown(); }
            stopped.get(2, TimeUnit.SECONDS);
        }
        assertFalse(state.isConnected());
    }
}
