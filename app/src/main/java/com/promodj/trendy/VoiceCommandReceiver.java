package com.promodj.trendy;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Внешний вход для голосовых команд Quasar Bridge / ADB.
 * Жанровые команды загружают ленту в фоне и запускают PlayerService с первого трека;
 * транспортные команды пересылаются уже работающему PlayerService.
 */
public class VoiceCommandReceiver extends BroadcastReceiver {

    private static final String TAG = "TrendyVoice";

    public static final String ACTION_PLAY_GENRE = "com.promodj.trendy.action.PLAY_GENRE";
    public static final String EXTRA_GENRE = "genre";
    public static final String EXTRA_FILTER = "filter";
    public static final int DEFAULT_FILTER = 2; // tracks_and_remixes: сразу трек, а не микс

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    @Override
    public void onReceive(final Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        final Context app = context.getApplicationContext();
        final String action = intent.getAction();

        if (ACTION_PLAY_GENRE.equals(action)) {
            final String raw = intent.getStringExtra(EXTRA_GENRE);
            final String genre = VoiceGenres.normalize(raw);
            if (genre == null) {
                setResultCode(2);
                setResultData("unknown_genre");
                return;
            }
            int filter = intent.getIntExtra(EXTRA_FILTER, DEFAULT_FILTER);
            if (filter < 0 || filter > 2) {
                filter = DEFAULT_FILTER;
            }
            final int selectedFilter = filter;
            final PendingResult pending = goAsync();
            IO.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        final List<Track> tracks = PromoDjApi.fetch(genre, selectedFilter);
                        if (tracks == null || tracks.isEmpty()) {
                            pending.setResultCode(3);
                            pending.setResultData("empty_feed");
                            return;
                        }
                        TrackCache.save(app, genre, selectedFilter, tracks);
                        app.getSharedPreferences("trendy", Context.MODE_PRIVATE).edit()
                                .putString("genre", genre)
                                .putInt("filter", selectedFilter)
                                .apply();
                        ArrayList<Track> queue = new ArrayList<Track>(tracks);
                        PlayerService.play(app, queue, 0);
                        pending.setResultCode(0);
                        pending.setResultData("ok " + genre + " tracks=" + tracks.size());
                    } catch (Exception error) {
                        Log.w(TAG, "play genre failed: " + genre, error);
                        pending.setResultCode(4);
                        pending.setResultData("error " + error.getClass().getSimpleName());
                    } finally {
                        pending.finish();
                    }
                }
            });
            return;
        }

        if (isTransportAction(action)) {
            if (!isPlayerRunning(app)) {
                setResultCode(3);
                setResultData("not_running");
                return;
            }
            try {
                if (PlayerService.ACTION_SEEK.equals(action)) {
                    PlayerService.seek(app, intent.getIntExtra(PlayerService.EXTRA_SEEK_MS, 0));
                } else {
                    PlayerService.command(app, action);
                }
                setResultCode(0);
                setResultData("ok");
            } catch (Exception error) {
                Log.w(TAG, "transport command failed: " + action, error);
                setResultCode(4);
                setResultData("error " + error.getClass().getSimpleName());
            }
            return;
        }

        setResultCode(1);
        setResultData("unknown_action");
    }

    private static boolean isTransportAction(String action) {
        return PlayerService.ACTION_NEXT.equals(action)
                || PlayerService.ACTION_PREV.equals(action)
                || PlayerService.ACTION_STOP.equals(action)
                || PlayerService.ACTION_PAUSE.equals(action)
                || PlayerService.ACTION_RESUME.equals(action)
                || PlayerService.ACTION_TOGGLE.equals(action)
                || PlayerService.ACTION_SEEK.equals(action);
    }

    @SuppressWarnings("deprecation")
    private static boolean isPlayerRunning(Context context) {
        ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (manager == null) {
            return false;
        }
        List<ActivityManager.RunningServiceInfo> services =
                manager.getRunningServices(Integer.MAX_VALUE);
        if (services == null) {
            return false;
        }
        String target = PlayerService.class.getName();
        for (ActivityManager.RunningServiceInfo info : services) {
            if (info.service != null && target.equals(info.service.getClassName())) {
                return true;
            }
        }
        return false;
    }
}
