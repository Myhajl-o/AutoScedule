package com.auto.schedule.data;

import com.auto.schedule.model.UserData;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Спільна HTTP-частина для джерел розкладу.
 *
 * <p>
 * Сервер «ПС-Розклад» приймає GET-запит до
 * {@code /cgi-bin/timetable_export.cgi} (див. форму
 * {@code timetable_export.cgi#form_begin}) з полями {@code req_type},
 * {@code req_mode}, {@code req_format}, {@code coding_mode},
 * {@code begin_date}, {@code end_date}, {@code OBJ_name},
 * {@code ros_text} та {@code all_stream_components}. Розклад
 * запрошується в XML ({@code req_format=xml}) окремими стовпчиками
 * ({@code ros_text=separated}) і з повним складом потоку
 * ({@code all_stream_components=yes}). Дати
 * {@code begin_date}/{@code end_date} беруться з {@link ScheduleRange} у
 * форматі {@code dd.MM.yyyy}. Параметри запиту кодуються в
 * <b>windows-1251</b>, оскільки саме це кодування підтримує сервер
 * (кирилиця в назві групи або імені викладача), а тіло відповіді
 * декодується з урахуванням charset із {@code Content-Type} (fallback —
 * windows-1251).</p>
 *
 * <p>
 * Нащадки знають лише адресу сервера та режим/об'єкт для своєї ролі;
 * уся робота з мережею й кодуванням зібрана тут.
 * </p>
 */
abstract class HttpSchedule implements GetDataSchedule {

  /** Кодування сервера (у відповіді вказано {@code charset=WINDOWS-1251}). */
  protected static final String SERVER_CHARSET = "windows-1251";

  /** Кодування, яке очікує сервер у параметрі {@code coding_mode}. */
  private static final String CODING_MODE = "WINDOWS-1251";

  /** Шлях CGI-експорту розкладу. */
  protected static final String TIMETABLE_EXPORT_PATH = "/timetable_export.cgi";

  /** Режим запиту розкладу групи. */
  protected static final String MODE_GROUP = "group";

  /** Режим запиту розкладу викладача. */
  protected static final String MODE_TEACHER = "teacher";

  private static final int TIMEOUT_MS = 20000;

  @Override
  public final String get(UserData data, ScheduleRange range) {
    if (data == null) {
      throw new IllegalArgumentException("Дані користувача не задані");
    }
    if (range == null) {
      throw new IllegalArgumentException("Діапазон дат розкладу не заданий");
    }

    return getText(buildRequestUrl(data, range));
  }

  /** @return адреса сервера розкладу для цього джерела */
  protected abstract String domen();

  /**
   * Додає поля форми, специфічні для ролі користувача.
   *
   * @param fields мапа, яку треба заповнити (порядок зберігається)
   * @param url    повна адреса сторінки розкладу
   * @param data   дані користувача
   */
  protected abstract void fillFields(Map<String, String> fields, String url, UserData data);

  /**
   * Формує повну адресу GET-запиту з параметрами експорту розкладу.
   *
   * @param data  дані користувача
   * @param range діапазон дат
   * @return адреса із закодованим у windows-1251 query-рядком
   */
  String buildRequestUrl(UserData data, ScheduleRange range) {
    if (data == null) {
      throw new IllegalArgumentException("Дані користувача не задані");
    }
    if (range == null) {
      throw new IllegalArgumentException("Діапазон дат розкладу не заданий");
    }

    String url = buildUrl(domen());
    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("req_type", "rozklad");
    fillFields(fields, url, data);
    fields.put("req_format", "xml");
    fields.put("ros_text", "separated");
    fields.put("all_stream_components", "yes");
    fields.put("begin_date", range.startText());
    fields.put("end_date", range.endText());
    fields.put("coding_mode", CODING_MODE);

    String query = buildQuery(fields);
    return url + (url.contains("?") ? "&" : "?") + query;
  }

  // ------------------------------------------------------------------
  // Мережа
  // ------------------------------------------------------------------

  /**
   * Виконує GET-запит і повертає тіло відповіді у кодуванні сервера.
   *
   * <p>Метод спільний для запиту розкладу та для {@code obj_list}
   * (переліку груп або викладачів), тому не прив'язаний до
   * {@link UserData}.</p>
   *
   * @param requestUrl повна адреса із query-рядком
   * @return тіло відповіді
   */
  static String getText(String requestUrl) {
    HttpURLConnection connection = null;
    try {
      connection = (HttpURLConnection) new URL(requestUrl).openConnection();
      connection.setRequestMethod("GET");
      connection.setConnectTimeout(TIMEOUT_MS);
      connection.setReadTimeout(TIMEOUT_MS);
      connection.setDoInput(true);
      connection.setUseCaches(false);
      connection.setRequestProperty("Accept", "application/xml, text/xml");
      connection.setRequestProperty("Accept-Charset", SERVER_CHARSET);

      int status = connection.getResponseCode();
      if (status != HttpURLConnection.HTTP_OK) {
        throw new IllegalStateException("Сервер повернув HTTP " + status + " (" + requestUrl + ")");
      }

      return readResponse(connection);
    } catch (IOException e) {
      throw new IllegalStateException("Не вдалося отримати дані з " + requestUrl, e);
    } finally {
      if (connection != null) {
        connection.disconnect();
      }
    }
  }

  /** Query-рядок запиту у форматі HTML-форми (application/x-www-form-urlencoded). */
  static String buildQuery(Map<String, String> fields) {
    StringBuilder query = new StringBuilder();
    for (Map.Entry<String, String> field : fields.entrySet()) {
      if (query.length() > 0) {
        query.append('&');
      }
      query.append(field.getKey()).append('=').append(urlEncode(field.getValue()));
    }
    return query.toString();
  }

  /** Кодує значення у windows-1251 (кирилиця в назві групи або імені). */
  static String urlEncode(String value) {
    if (value == null) {
      return "";
    }
    try {
      return URLEncoder.encode(value, SERVER_CHARSET);
    } catch (UnsupportedEncodingException e) {
      throw new IllegalStateException("Кодування " + SERVER_CHARSET + " недоступне", e);
    }
  }

  /**
   * Нормалізує адресу сервера до повної адреси CGI-експорту.
   * Приймає {@code asu.ifntung.edu.ua}, {@code https://host/},
   * {@code .../timetable_export.cgi} або посилання з якорем
   * {@code #form_begin}.
   */
  static String buildUrl(String domen) {
    if (domen == null || domen.trim().isEmpty()) {
      throw new IllegalArgumentException("Домен не задано");
    }

    String base = domen.trim();
    if (!base.startsWith("http://") && !base.startsWith("https://")) {
      base = "http://" + base;
    }

    int hash = base.indexOf('#');
    if (hash >= 0) {
      base = base.substring(0, hash);
    }
    while (base.endsWith("/")) {
      base = base.substring(0, base.length() - 1);
    }

    if (base.contains("timetable_export.cgi")) {
      return base;
    }
    if (base.contains("timetable.cgi")) {
      base = base.replace("timetable.cgi", "timetable_export.cgi");
      int query = base.indexOf('?');
      if (query >= 0) {
        base = base.substring(0, query);
      }
      return base;
    }
    return base + TIMETABLE_EXPORT_PATH;
  }

  /** Читає тіло відповіді, поважаючи charset із Content-Type (fallback — windows-1251). */
  private static String readResponse(HttpURLConnection connection) throws IOException {
    Charset charset = resolveCharset(connection.getContentType());

    try (InputStream in = connection.getInputStream()) {
      ByteArrayOutputStream buffer = new ByteArrayOutputStream();
      byte[] chunk = new byte[8192];
      int read;
      while ((read = in.read(chunk)) != -1) {
        buffer.write(chunk, 0, read);
      }
      return new String(buffer.toByteArray(), charset);
    }
  }

  private static Charset resolveCharset(String contentType) {
    if (contentType != null) {
      int index = contentType.toLowerCase().indexOf("charset=");
      if (index >= 0) {
        String name = contentType.substring(index + "charset=".length()).trim();
        int semicolon = name.indexOf(';');
        if (semicolon >= 0) {
          name = name.substring(0, semicolon);
        }
        name = name.replace("\"", "").trim();
        try {
          return Charset.forName(name);
        } catch (RuntimeException ignored) {
          // невідоме кодування — беремо кодування сервера
        }
      }
    }
    return Charset.forName(SERVER_CHARSET);
  }
}
