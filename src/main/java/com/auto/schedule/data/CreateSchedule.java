package com.auto.schedule.data;

import com.auto.schedule.constants.Constants;
import com.auto.schedule.model.Lesson;
import com.auto.schedule.model.Schedule;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import java.io.IOException;
import java.io.StringReader;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;

/**
 * Перетворює XML-відповідь розкладу (ПС-Розклад, {@code psrozklad_export})
 * у модель {@link Schedule}.
 *
 * <p>Сервер повертає розклад за запитаний діапазон дат, тому
 * {@link #creating(String)} групує заняття за датами і повертає
 * {@code List<Schedule>} — по одному {@link Schedule} на день. Кожен
 * {@code Schedule}, як і раніше, містить заняття лише за один день.</p>
 *
 * <p>Розбір розділений на два кроки, як у діаграмі класів:</p>
 * <ol>
 *   <li>{@link #parsing(String)} — потоково читає XML (SAX) і витягує
 *       пласкі записи по одному {@code <item>};</li>
 *   <li>{@link #forming(List)} — з кожного запису будує {@link Lesson}:
 *       дату й час бере з {@code date}/{@code lesson_time}, назву, тип,
 *       аудиторію та позначку онлайн — із відповідних тегів.</li>
 * </ol>
 */
public class CreateSchedule {

  /** Розділювач полів у записі, який повертає {@link #parsing(String)}. */
  private static final char FIELD_SEPARATOR = '\t';

  /** Кількість полів у записі {@link #parsing(String)}. */
  private static final int RECORD_FIELDS = 9;

  private static final DateTimeFormatter DATE_FORMAT =
      DateTimeFormatter.ofPattern("dd.MM.yyyy");

  private static final Pattern LESSON_TIME = Pattern.compile(
      "^\\s*(\\d{1,2})[:.](\\d{2})\\s*[-–—]\\s*(\\d{1,2})[:.](\\d{2})\\s*$");

  /** Теги XML-відповіді CGI-експорту. */
  private static final String ROOT_TAG = "psrozklad_export";
  private static final String ITEM_TAG = "item";
  private static final String CODE_TAG = "code";
  private static final String ERROR_MESSAGE_TAG = "error_message";

  /** Код сервера «за запитом нічого не знайдено» — це не помилка, а порожній розклад. */
  private static final String CODE_EMPTY = "-4";

  /** Заняття в межах дня впорядковуються за часом початку. */
  private static final Comparator<Lesson> BY_START = new Comparator<Lesson>() {
    @Override
    public int compare(Lesson first, Lesson second) {
      if (first.startsAt == null && second.startsAt == null) {
        return 0;
      }
      if (first.startsAt == null) {
        return 1;
      }
      if (second.startsAt == null) {
        return -1;
      }
      return first.startsAt.compareTo(second.startsAt);
    }
  };

  /**
   * Розбирає XML у список пласких записів {@code <item>}.
   *
   * <p>Порядок полів запису: дата, номер пари, час, назва, тип, аудиторія,
   * група, викладач, ознака онлайн-заняття.</p>
   *
   * @param data XML-відповідь сервера
   * @return записи в порядку XML; порожній список, якщо відповідь порожня
   *         або сервер повідомив, що занять немає
   * @throws IllegalStateException якщо XML некоректний, це не розклад або
   *                               сервер повернув помилку
   */
  public List<String> parsing(String data) {
    if (data == null || data.trim().isEmpty()) {
      return new ArrayList<>();
    }

    ScheduleXmlHandler handler = new ScheduleXmlHandler();
    try {
      SAXParserFactory factory = SAXParserFactory.newInstance();
      setFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
      setFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
      setFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);

      XMLReader reader = factory.newSAXParser().getXMLReader();
      reader.setContentHandler(handler);
      reader.setErrorHandler(handler);
      // Рядок уже декодований із windows-1251 у Java String, тому прибираємо
      // XML-декларацію, щоб парсер не намагався перекодувати текст.
      reader.parse(new InputSource(new StringReader(withoutXmlDeclaration(data))));
    } catch (ParserConfigurationException | SAXException | IOException e) {
      throw new IllegalStateException("Не вдалося розібрати XML розкладу", e);
    }

    if (!ROOT_TAG.equals(handler.rootTag)) {
      throw new IllegalStateException(
          "Сервер не повернув розклад — неочікуваний корінь XML");
    }

    String code = handler.code;
    if (code != null && !code.isEmpty() && !"0".equals(code)) {
      if (CODE_EMPTY.equals(code)) {
        return new ArrayList<>();
      }
      String message = handler.errorMessage;
      if (message == null || message.isEmpty()) {
        message = "Сервер повернув помилку (код " + code + ")";
      }
      throw new IllegalStateException("Сервер не повернув розклад: " + message);
    }
    if ((code == null || code.isEmpty())
        && handler.errorMessage != null && !handler.errorMessage.isEmpty()) {
      throw new IllegalStateException(
          "Сервер не повернув розклад: " + handler.errorMessage);
    }

    return handler.records;
  }

  /**
   * Будує заняття з записів, отриманих у {@link #parsing(String)}.
   *
   * @param param записи у форматі, який повертає {@link #parsing(String)}
   * @return список занять; ніколи не {@code null}
   */
  public List<Lesson> forming(List<String> param) {
    List<Lesson> lessons = new ArrayList<>();
    if (param == null) {
      return lessons;
    }

    ZoneId zone = Constants.UNIVERSITY_ZONE;
    Map<String, Integer> occurrences = new LinkedHashMap<>();
    for (String raw : param) {
      if (raw == null || raw.isEmpty()) {
        continue;
      }

      String[] fields = raw.split(String.valueOf(FIELD_SEPARATOR), -1);
      if (fields.length < RECORD_FIELDS) {
        continue;
      }

      String dateText = fields[0].trim();
      LocalDate day = parseDate(dateText);
      if (day == null) {
        continue;
      }

      String subject = emptyToNull(fields[3]);
      if (subject == null) {
        continue;
      }

      String number = emptyToNull(fields[1]);
      if (number == null) {
        number = "0";
      }
      String key = dateText + "#" + number;
      Integer count = occurrences.get(key);
      int ordinal = count == null ? 1 : count + 1;
      occurrences.put(key, ordinal);

      LocalTime[] times = parseLessonTime(fields[2]);
      ZonedDateTime startsAt = times == null
          ? null : day.atTime(times[0]).atZone(zone);
      ZonedDateTime endsAt = times == null
          ? null : day.atTime(times[1]).atZone(zone);

      String type = emptyToNull(fields[4]);
      String room = emptyToNull(fields[5]);
      String group = emptyToNull(fields[6]);
      String teacher = emptyToNull(fields[7]);
      boolean remote = emptyToNull(fields[8]) != null;

      lessons.add(new Lesson(key + "#" + ordinal,
          composeSubject(subject, type, room, remote),
          startsAt, endsAt, group, teacher));
    }
    return lessons;
  }

  /**
   * Повний цикл: XML → розклад за діапазон дат.
   *
   * <p>Заняття групуються за датою; кожен елемент результату містить
   * заняття лише за один день. Дні впорядковані за датою, заняття в
   * межах дня — за часом початку.</p>
   *
   * @param data XML-відповідь розкладу
   * @return список днів; порожній список, якщо сервер не має занять
   * @throws IllegalArgumentException якщо XML порожній
   * @throws IllegalStateException    якщо сервер повернув не розклад або
   *                                  помилку (неправильні параметри запиту)
   */
  public List<Schedule> creating(String data) {
    if (data == null || data.trim().isEmpty()) {
      throw new IllegalArgumentException("Сервер повернув порожню відповідь розкладу");
    }
    return groupByDay(forming(parsing(data)));
  }

  /**
   * Повний цикл для конкретного дня: XML → {@link Schedule} із заняттями
   * саме за вказану дату.
   *
   * @param data XML-відповідь розкладу
   * @param day  дата, за яку потрібні заняття
   * @return розклад із часом оновлення {@code now} та заняттями за {@code day}
   * @throws IllegalArgumentException якщо XML порожній або дата не задана
   * @throws IllegalStateException    якщо сервер повернув не розклад або помилку
   */
  public Schedule creating(String data, LocalDate day) {
    if (day == null) {
      throw new IllegalArgumentException("Дата розкладу не задана");
    }
    return selectDay(creating(data), day);
  }

  /**
   * Вибирає з розкладу заняття за вказаний день.
   *
   * <p>Якщо такого дня у відповіді сервера немає, повертається порожній
   * {@link Schedule} з часом оновлення всього розкладу — це нормальна
   * ситуація, наприклад для вихідного дня.</p>
   *
   * @param days розклад за діапазон; може бути {@code null}
   * @param day  потрібна дата; не може бути {@code null}
   * @return розклад за цей день; ніколи не {@code null}
   */
  public static Schedule selectDay(List<Schedule> days, LocalDate day) {
    if (day == null) {
      throw new IllegalArgumentException("Дата розкладу не задана");
    }

    List<Lesson> selected = new ArrayList<>();
    ZonedDateTime updateTime = null;

    if (days != null) {
      for (Schedule schedule : days) {
        if (schedule == null) {
          continue;
        }
        if (updateTime == null) {
          updateTime = schedule.updateTime;
        }
        if (schedule.sched == null) {
          continue;
        }
        for (Lesson lesson : schedule.sched) {
          if (lesson != null && lesson.startsAt != null
              && day.equals(lesson.startsAt.toLocalDate())) {
            selected.add(lesson);
          }
        }
      }
    }

    Collections.sort(selected, BY_START);
    return new Schedule(updateTime == null ? ZonedDateTime.now() : updateTime, selected);
  }

  // ------------------------------------------------------------------
  // Внутрішнє: групування
  // ------------------------------------------------------------------

  /**
   * Групує заняття за датою, зберігаючи порядок днів.
   *
   * @param lessons усі заняття, розібрані зі сторінки
   * @return по одному {@link Schedule} на кожен день із заняттями
   */
  private List<Schedule> groupByDay(List<Lesson> lessons) {
    Map<LocalDate, List<Lesson>> byDay = new TreeMap<>();
    if (lessons != null) {
      for (Lesson lesson : lessons) {
        if (lesson == null || lesson.startsAt == null) {
          continue;
        }
        LocalDate day = lesson.startsAt.toLocalDate();
        List<Lesson> dayLessons = byDay.get(day);
        if (dayLessons == null) {
          dayLessons = new ArrayList<>();
          byDay.put(day, dayLessons);
        }
        dayLessons.add(lesson);
      }
    }

    ZonedDateTime updateTime = ZonedDateTime.now();
    List<Schedule> days = new ArrayList<>(byDay.size());
    for (List<Lesson> dayLessons : byDay.values()) {
      Collections.sort(dayLessons, BY_START);
      days.add(new Schedule(updateTime, dayLessons));
    }
    return days;
  }

  // ------------------------------------------------------------------
  // Внутрішнє: розбір XML
  // ------------------------------------------------------------------

  private static void setFeature(SAXParserFactory factory, String feature, boolean value) {
    try {
      factory.setFeature(feature, value);
    } catch (ParserConfigurationException | SAXException | RuntimeException ignored) {
      // деякі реалізації SAX на Android не підтримують окремі feature
    }
  }

  private static String withoutXmlDeclaration(String xml) {
    String content = xml.trim();
    if (content.startsWith("\uFEFF")) {
      content = content.substring(1).trim();
    }
    if (content.startsWith("<?xml")) {
      int end = content.indexOf("?>");
      if (end >= 0) {
        content = content.substring(end + 2).trim();
      }
    }
    return content;
  }

  /** Потоково збирає поля кожного {@code <item>} та службові теги відповіді. */
  private static final class ScheduleXmlHandler extends DefaultHandler {

    final List<String> records = new ArrayList<>();
    String rootTag;
    String code;
    String errorMessage;

    private boolean inItem;
    private String currentField;
    private String outsideField;
    private final StringBuilder text = new StringBuilder();
    private final Map<String, String> item = new LinkedHashMap<>();

    @Override
    public void startElement(String uri, String localName, String qName, Attributes attributes) {
      String tag = tagName(localName, qName);
      if (rootTag == null) {
        rootTag = tag;
      }

      if (ITEM_TAG.equals(tag) && !inItem) {
        inItem = true;
        currentField = null;
        outsideField = null;
        item.clear();
        text.setLength(0);
      } else if (inItem) {
        currentField = tag;
        text.setLength(0);
      } else {
        outsideField = (CODE_TAG.equals(tag) || ERROR_MESSAGE_TAG.equals(tag)) ? tag : null;
        text.setLength(0);
      }
    }

    @Override
    public void characters(char[] ch, int start, int length) {
      if ((inItem && currentField != null) || (!inItem && outsideField != null)) {
        text.append(ch, start, length);
      }
    }

    @Override
    public void endElement(String uri, String localName, String qName) {
      String tag = tagName(localName, qName);
      if (ITEM_TAG.equals(tag) && inItem) {
        addRecord();
        inItem = false;
        currentField = null;
        item.clear();
      } else if (inItem && tag.equals(currentField)) {
        item.put(tag, normalize(text.toString()));
        currentField = null;
      } else if (!inItem && tag.equals(outsideField)) {
        String value = normalize(text.toString());
        if (CODE_TAG.equals(tag)) {
          code = value;
        } else if (ERROR_MESSAGE_TAG.equals(tag)) {
          errorMessage = value;
        }
        outsideField = null;
      }
    }

    @Override
    public void error(SAXParseException e) throws SAXException {
      throw e;
    }

    @Override
    public void fatalError(SAXParseException e) throws SAXException {
      throw e;
    }

    private void addRecord() {
      String date = value("date");
      String title = value("title");
      if (date == null || title == null) {
        return;
      }

      String number = value("lesson_number");
      if (number == null) {
        number = value("lesson_name");
      }
      if (number == null) {
        number = "0";
      }

      String teacher = joinNonEmpty(value("teacher"), value("teachers_add"));
      String online = value("online");

      records.add(joinFields(
          date,
          number,
          nullToEmpty(value("lesson_time")),
          title,
          nullToEmpty(value("type")),
          nullToEmpty(value("room")),
          nullToEmpty(value("group")),
          nullToEmpty(teacher),
          nullToEmpty(online)));
    }

    private String value(String tag) {
      return emptyToNull(item.get(tag));
    }

    private static String joinNonEmpty(String first, String second) {
      if (first == null) {
        return second;
      }
      if (second == null) {
        return first;
      }
      return first + ", " + second;
    }

    private static String joinFields(String... fields) {
      StringBuilder result = new StringBuilder();
      for (int i = 0; i < fields.length; i++) {
        if (i > 0) {
          result.append(FIELD_SEPARATOR);
        }
        result.append(fields[i] == null ? "" : fields[i]);
      }
      return result.toString();
    }

    private static String tagName(String localName, String qName) {
      return localName != null && !localName.isEmpty() ? localName : qName;
    }
  }

  // ------------------------------------------------------------------
  // Внутрішнє: поля та час
  // ------------------------------------------------------------------

  /**
   * {@link Lesson} не має окремих полів для типу заняття та аудиторії,
   * тому дописуємо їх у назву: {@code "Вища математика (Пр, 4.312.ауд.)"}.
   */
  private static String composeSubject(String subject, String type, String room, boolean remote) {
    List<String> details = new ArrayList<>(2);
    if (type != null) {
      details.add(type);
    }
    if (room != null) {
      details.add(room);
    } else if (remote) {
      details.add("дистанційно");
    }

    if (details.isEmpty()) {
      return subject;
    }
    return subject + " (" + join(details) + ")";
  }

  private static String join(List<String> values) {
    StringBuilder result = new StringBuilder();
    for (String value : values) {
      if (result.length() > 0) {
        result.append(", ");
      }
      result.append(value);
    }
    return result.toString();
  }

  private static String normalize(String value) {
    if (value == null) {
      return "";
    }
    return value.replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }

  private static String emptyToNull(String value) {
    if (value == null) {
      return null;
    }
    String normalized = normalize(value);
    return normalized.isEmpty() ? null : normalized;
  }

  private static LocalDate parseDate(String value) {
    if (value == null || value.isEmpty()) {
      return null;
    }
    try {
      return LocalDate.parse(value, DATE_FORMAT);
    } catch (RuntimeException e) {
      return null;
    }
  }

  /** Розбирає {@code "08:00-09:20"} у пару часів; {@code null}, якщо формат інший. */
  private static LocalTime[] parseLessonTime(String value) {
    if (value == null) {
      return null;
    }
    Matcher matcher = LESSON_TIME.matcher(value);
    if (!matcher.matches()) {
      return null;
    }
    try {
      LocalTime start = LocalTime.of(
          Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)));
      LocalTime end = LocalTime.of(
          Integer.parseInt(matcher.group(3)), Integer.parseInt(matcher.group(4)));
      return new LocalTime[] {start, end};
    } catch (RuntimeException e) {
      return null;
    }
  }
}
