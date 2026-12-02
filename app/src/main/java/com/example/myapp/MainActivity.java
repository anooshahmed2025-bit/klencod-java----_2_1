import 'package:adhan/adhan.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:timezone/data/latest_all.dart' as tz;
import 'package:timezone/timezone.dart' as tz;

class AdhanService {
  static final FlutterLocalNotificationsPlugin _notifications =
      FlutterLocalNotificationsPlugin();

  static const String _channelId = 'adhan_channel_v1';
  static const String _channelName = 'منبه الأذان';

  static Future<void> initAndScheduleToday({
    double latitude = 30.0444, // القاهرة افتراضياً
    double longitude = 31.2357,
  }) async {
    tz.initializeTimeZones();
    tz.setLocalLocation(tz.getLocation('Africa/Cairo'));

    const androidInit = AndroidInitializationSettings('@mipmap/ic_launcher');
    const initSettings = InitializationSettings(android: androidInit);

    await _notifications.initialize(initSettings);

    final androidPlugin = _notifications
        .resolvePlatformSpecificImplementation<
            AndroidFlutterLocalNotificationsPlugin>();
    await androidPlugin?.requestNotificationsPermission();
    await androidPlugin?.requestExactAlarmsPermission();

    await scheduleDailyPrayers(latitude: latitude, longitude: longitude);
  }

  static Future<void> scheduleDailyPrayers({
    required double latitude,
    required double longitude,
  }) async {
    await _notifications.cancelAll();

    final params = CalculationMethod.egyptian.getParameters();
    params.madhab = Madhab.shafi;

    final coordinates = Coordinates(latitude, longitude);
    final now = DateTime.now();
    final dateComponents = DateComponents.from(now);
    final prayerTimes = PrayerTimes(coordinates, dateComponents, params);

    final prayers = <int, MapEntry<String, DateTime>>{
      1: MapEntry('الفجر', prayerTimes.fajr),
      2: MapEntry('الظهر', prayerTimes.dhuhr),
      3: MapEntry('العصر', prayerTimes.asr),
      4: MapEntry('المغرب', prayerTimes.maghrib),
      5: MapEntry('العشاء', prayerTimes.isha),
    };

    for (final entry in prayers.entries) {
      final id = entry.key;
      final name = entry.value.key;
      var scheduledTime = entry.value.value;

      // لو وقت الصلاة فات اليوم، نجدوله لبكرة
      if (scheduledTime.isBefore(now)) {
        final tomorrow = DateComponents.from(now.add(const Duration(days: 1)));
        final tomorrowTimes = PrayerTimes(coordinates, tomorrow, params);
        scheduledTime = _getPrayerById(tomorrowTimes, id);
      }

      await _scheduleAdhanNotification(
        id: id,
        prayerName: name,
        dateTime: scheduledTime,
      );
    }
  }

  static DateTime _getPrayerById(PrayerTimes times, int id) {
    switch (id) {
      case 1:
        return times.fajr;
      case 2:
        return times.dhuhr;
      case 3:
        return times.asr;
      case 4:
        return times.maghrib;
      case 5:
      default:
        return times.isha;
    }
  }

  static Future<void> _scheduleAdhanNotification({
    required int id,
    required String prayerName,
    required DateTime dateTime,
  }) async {
    const androidDetails = AndroidNotificationDetails(
      _channelId,
      _channelName,
      channelDescription: 'تنبيه دخول وقت الصلاة بصوت الأذان',
      importance: Importance.max,
      priority: Priority.high,
      sound: RawResourceAndroidNotificationSound('adhan_takbeer'),
      playSound: true,
      category: AndroidNotificationCategory.alarm,
      fullScreenIntent: true,
    );

    const details = NotificationDetails(android: androidDetails);

    final tzTime = tz.TZDateTime.from(dateTime, tz.local);

    await _notifications.zonedSchedule(
      id,
      'حان الآن موعد أذان $prayerName',
      'الله أكبر، الله أكبر — حي على الصلاة',
      tzTime,
      details,
      androidScheduleMode: AndroidScheduleMode.exactAllowWhileIdle,
      uiLocalNotificationDateInterpretation:
          UILocalNotificationDateInterpretation.absoluteTime,
    );
  }
}