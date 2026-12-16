package com.auto.schedule.data;

import com.auto.schedule.model.UserData;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Спільна HTTP-частина для джерел розкладу.
 *
 * <p>Сервер «ПС-Розклад v.5.4» приймає звичайну HTML-форму
 * ({@code POST /timetable.cgi?n=700}) з полями {@code faculty},
 * {@code teacher}, {@code course}, {@code group}, {@code sdate},
 * {@code edate}, {@code n}. Дати {@code sdate}/{@code edate} беруться
 * з {@link ScheduleRange} у форматі {@code dd.MM.yyyy}. Сторінка
 * віддається у кодуванні <b>windows-1251</b>, тому і параметри форми,
 * і відповідь кодуються/декодуються саме в ньому.</p>
 *
 * <p>Нащадки знають лише адресу сервера та набір полів для своєї ролі;
 * уся робота з мережею й кодуванням зібрана тут.</p>
 */
abstract class HttpSchedule implements GetDataSchedule {

  /** Кодування сервера (у html: {@code <meta charset="windows-1251">}). */
  protected static final String SERVER_CHARSET = "windows-1251";

  /** Шлях сторінки з формою та результатом (n=700 — «Розклад занять»). */
  protected static final String TIMETABLE_PATH = "/timetable.cgi?n=700";

  /** Код сторінки розкладу в параметрі {@code n}. */
  protected static final String TIMETABLE_PAGE = "700";

  private static final int TIMEOUT_MS = 20000;

  /** Пункт списку факультетів у формі: {@code <option value="1015">Назва</option>}. */
  private static final Pattern FACULTY_OPTION = Pattern.compile(
      "<option\\s+value=\"(\\d+)\"[^>]*>(.*?)</option>",
      Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

  @Override
  public final String get(UserData data, ScheduleRange range) {
    if (data == null) {
      throw new IllegalArgumentException("Дані користувача не задані");
    }
    if (range == null) {
      throw new IllegalArgumentException("Діапазон дат розкладу не заданий");
    }

    String url = buildUrl(domen());
    Map<String, String> fields = new LinkedHashMap<>();
    fillFields(fields, url, data);
    fields.put("sdate", range.startText());
    fields.put("edate", range.endText());
    fields.put("n", TIMETABLE_PAGE);
    return post(url, fields);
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

  // ------------------------------------------------------------------
  // Мережа
  // ------------------------------------------------------------------

  private String post(String url, Map<String, String> fields) {
    byte[] payload = buildBody(fields).getBytes(Charset.forName(SERVER_CHARSET));

    HttpURLConnection connection = null;
    try {
      connection = (HttpURLConnection) new URL(url).openConnection();
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(TIMEOUT_MS);
      connection.setReadTimeout(TIMEOUT_MS);
      connection.setDoOutput(true);
      connection.setDoInput(true);
      connection.setUseCaches(false);
      connection.setRequestProperty("Content-Type",
          "application/x-www-form-urlencoded; charset=" + SERVER_CHARSET);
      connection.setRequestProperty("Accept", "text/html");
      connection.setRequestProperty("Accept-Charset", SERVER_CHARSET);
      connection.setFixedLengthStreamingMode(payload.length);

      try (OutputStream out = connection.getOutputStream()) {
        out.write(payload);
        out.flush();
      }

      int status = connection.getResponseCode();
      if (status != HttpURLConnection.HTTP_OK) {
        throw new IllegalStateException("Сервер повернув HTTP " + status + " (" + url + ")");
      }

      return readResponse(connection);
    } catch (IOException e) {
      throw new IllegalStateException("Не вдалося отримати розклад з " + url, e);
    } finally {
      if (connection != null) {
        connection.disconnect();
      }
    }
  }

  /** Тіло POST-запиту у форматі HTML-форми (application/x-www-form-urlencoded). */
  private String buildBody(Map<String, String> fields) {
    StringBuilder body = new StringBuilder();
    for (Map.Entry<String, String> field : fields.entrySet()) {
      if (body.length() > 0) {
        body.append('&');
      }
      body.append(field.getKey()).append('=').append(urlEncode(field.getValue()));
    }
    return body.toString();
  }

  /** Кодує значення у windows-1251 (кирилиця в назві групи або імені). */
  private String urlEncode(String value) {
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
   * Нормалізує домен до повної адреси сторінки розкладу.
   * Приймає {@code asu.ifntung.edu.ua}, {@code http://host},
   * {@code https://host/} або вже готове посилання
   * {@code .../timetable.cgi?n=700}.
   */
  private String buildUrl(String domen) {
    if (domen == null || domen.trim().isEmpty()) {
      throw new IllegalArgumentException("Домен не задано");
    }

    String base = domen.trim();
    if (!base.startsWith("http://") && !base.startsWith("https://")) {
      base = "http://" + base;
    }
    while (base.endsWith("/")) {
      base = base.substring(0, base.length() - 1);
    }

    if (base.contains("timetable.cgi")) {
      if (base.matches(".*[?&]n=\\d+.*")) {
        return base;
      }
      return base + (base.contains("?") ? "&" : "?") + "n=" + TIMETABLE_PAGE;
    }
    return base + TIMETABLE_PATH;
  }

  /**
   * Перетворює назву факультету на його числовий id, який очікує форма
   * сервера. Потрібно лише студентові: викладач надсилає {@code faculty=0}.
   */
  protected String resolveFaculty(String url, String faculty) {
    if (faculty == null) {
      return "";
    }

    String value = faculty.trim();
    if (value.isEmpty() || value.matches("\\d+")) {
      return value;
    }

    String formPage = getFormPage(url);
    if (formPage == null) {
      return value;
    }

    String needle = value.toLowerCase();
    Matcher matcher = FACULTY_OPTION.matcher(formPage);
    while (matcher.find()) {
      String label = cleanText(matcher.group(2)).toLowerCase();
      if (label.equals(needle) || label.startsWith(needle)) {
        return matcher.group(1);
      }
    }
    return value;
  }

  /** GET-запит сторінки з формою; {@code null}, якщо її не вдалося отримати. */
  private String getFormPage(String url) {
    HttpURLConnection connection = null;
    try {
      connection = (HttpURLConnection) new URL(url).openConnection();
      connection.setRequestMethod("GET");
      connection.setConnectTimeout(TIMEOUT_MS);
      connection.setReadTimeout(TIMEOUT_MS);
      connection.setUseCaches(false);
      connection.setRequestProperty("Accept", "text/html");
      connection.setRequestProperty("Accept-Charset", SERVER_CHARSET);

      if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
        return null;
      }
      return readResponse(connection);
    } catch (IOException e) {
      return null;
    } finally {
      if (connection != null) {
        connection.disconnect();
      }
    }
  }

  /** Прибирає теги та HTML-сутності з підпису {@code <option>}. */
  private String cleanText(String value) {
    if (value == null) {
      return "";
    }
    String text = value.replaceAll("<[^>]*>", " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'");
    return text.replaceAll("\\s+", " ").trim();
  }

  /** Читає тіло відповіді, поважаючи charset із Content-Type (fallback — windows-1251). */
  private String readResponse(HttpURLConnection connection) throws IOException {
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

  private Charset resolveCharset(String contentType) {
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
