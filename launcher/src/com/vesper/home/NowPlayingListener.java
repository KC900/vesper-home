package com.vesper.home;

import android.service.notification.NotificationListenerService;

/**
 * There only so Android lets Home ask which song is playing (1.9.0): Android shares the music apps' media sessions
 * with an app whose listener has notification access. It reads no notifications: nothing here is overridden.
 */
public final class NowPlayingListener extends NotificationListenerService {
}
