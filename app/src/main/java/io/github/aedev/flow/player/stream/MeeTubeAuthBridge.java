package io.github.aedev.flow.player.stream;

import androidx.annotation.Nullable;

import com.liskovsoft.googlecommon.common.helpers.RetrofitOkHttpHelper;

import java.util.Map;

/**
 * Syncs Flow's signed-in YouTube TV OAuth bearer token into MeeTube's {@link RetrofitOkHttpHelper}
 * auth header map so {@code MediaServiceCore} runs signed-in playback (TV_TIZEN, age-restricted,
 * members-only, and made-for-kids videos) with the exact same account session.
 *
 * Written in Java because {@code RetrofitOkHttpHelper} is {@code internal} in {@code :youtubeapi}
 * while its {@code @JvmStatic} {@code getAuthHeaders()} accessor is public on the JVM.
 */
public final class MeeTubeAuthBridge {
    private MeeTubeAuthBridge() {}

    public static void syncBearerAuth(@Nullable String authorizationHeader, @Nullable String pageId) {
        Map<String, String> headers = RetrofitOkHttpHelper.getAuthHeaders();
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            headers.put("Authorization", authorizationHeader);
            if (pageId != null && !pageId.isEmpty()) {
                headers.put("X-Goog-Pageid", pageId);
            } else {
                headers.remove("X-Goog-Pageid");
            }
        } else {
            headers.remove("Authorization");
            headers.remove("X-Goog-Pageid");
        }
    }
}
