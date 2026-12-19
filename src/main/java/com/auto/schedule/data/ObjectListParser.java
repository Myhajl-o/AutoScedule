package com.auto.schedule.data;

import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;

/**
 * Розбір XML-переліку {@code obj_list} від CGI-експорту.
 *
 * <p>Використовується потоковий SAX-парсер: у пам'яті не будується DOM
 * з усіма групами чи викладачами. Під час розбору зберігаються лише
 * назви елементів потрібного факультету/кафедри, а сам XML після
 * розбору більше не потрібен.</p>
 */
public final class ObjectListParser {

  private static final String DEPARTMENT_TAG = "department";
  private static final String NAME_TAG = "name";
  private static final String GROUP_TAG = "group";
  private static final String TEACHER_TAG = "teacher";

  private ObjectListParser() {
    // утилітарний клас
  }

  /**
   * Витягує назви груп вибраного факультету.
   *
   * @param xml            XML-відповідь {@code obj_list} для груп
   * @param departmentName назва факультету/підрозділу (атрибут {@code name}
   *                       елемента {@code department})
   * @return назви груп цього факультету в порядку XML; порожній список,
   *         якщо факультету немає
   */
  public static List<String> groupsForDepartment(String xml, String departmentName) {
    return parse(xml, departmentName, GROUP_TAG);
  }

  /**
   * Витягує ПІБ викладачів вибраної кафедри.
   *
   * @param xml            XML-відповідь {@code obj_list} для викладачів
   * @param departmentName назва кафедри (атрибут {@code name} елемента
   *                       {@code department})
   * @return ПІБ викладачів цієї кафедри в порядку XML; порожній список,
   *         якщо кафедри немає
   */
  public static List<String> teachersForDepartment(String xml, String departmentName) {
    return parse(xml, departmentName, TEACHER_TAG);
  }

  private static List<String> parse(String xml, String departmentName, String itemTag) {
    if (xml == null || xml.trim().isEmpty()
        || departmentName == null || departmentName.trim().isEmpty()) {
      return Collections.emptyList();
    }

    List<String> result = new ArrayList<>();
    try {
      SAXParserFactory factory = SAXParserFactory.newInstance();
      setFeature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
      setFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
      setFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);

      XMLReader reader = factory.newSAXParser().getXMLReader();
      DepartmentHandler handler = new DepartmentHandler(departmentName.trim(), itemTag, result);
      reader.setContentHandler(handler);
      reader.setErrorHandler(handler);
      // Рядок уже декодований із windows-1251 у Java String, тому прибираємо
      // XML-декларацію з іншим encoding, щоб парсер не намагався перекодувати.
      reader.parse(new InputSource(new StringReader(withoutXmlDeclaration(xml))));
    } catch (ParserConfigurationException | SAXException | IOException e) {
      throw new IllegalStateException("Не вдалося розібрати перелік об'єктів", e);
    }
    return Collections.unmodifiableList(result);
  }

  private static String withoutXmlDeclaration(String xml) {
    String content = xml.trim();
    if (content.startsWith("<?xml")) {
      int end = content.indexOf("?>");
      if (end >= 0) {
        content = content.substring(end + 2).trim();
      }
    }
    return content;
  }

  private static void setFeature(SAXParserFactory factory, String feature, boolean value) {
    try {
      factory.setFeature(feature, value);
    } catch (ParserConfigurationException | SAXException | RuntimeException ignored) {
      // деякі реалізації SAX на Android не підтримують окремі feature
    }
  }

  /** Збирає назви лише з потрібного {@code department}. */
  private static final class DepartmentHandler extends DefaultHandler {

    private final String wantedDepartment;
    private final String itemTag;
    private final List<String> result;

    private boolean inMatchingDepartment;
    private boolean inItem;
    private boolean inName;
    private final StringBuilder name = new StringBuilder();

    DepartmentHandler(String wantedDepartment, String itemTag, List<String> result) {
      this.wantedDepartment = wantedDepartment;
      this.itemTag = itemTag;
      this.result = result;
    }

    @Override
    public void startElement(String uri, String localName, String qName, Attributes attributes) {
      String tag = tagName(localName, qName);
      if (DEPARTMENT_TAG.equals(tag)) {
        String department = attributes.getValue("name");
        inMatchingDepartment = department != null
            && wantedDepartment.equals(department.trim());
        inItem = false;
        inName = false;
      } else if (inMatchingDepartment) {
        if (itemTag.equals(tag)) {
          inItem = true;
          inName = false;
          name.setLength(0);
        } else if (inItem && NAME_TAG.equals(tag)) {
          inName = true;
          name.setLength(0);
        }
      }
    }

    @Override
    public void characters(char[] ch, int start, int length) {
      if (inName) {
        name.append(ch, start, length);
      }
    }

    @Override
    public void endElement(String uri, String localName, String qName) {
      String tag = tagName(localName, qName);
      if (inName && NAME_TAG.equals(tag)) {
        String value = name.toString().trim();
        if (!value.isEmpty()) {
          result.add(value);
        }
        inName = false;
      } else if (inItem && itemTag.equals(tag)) {
        inItem = false;
      } else if (DEPARTMENT_TAG.equals(tag)) {
        inMatchingDepartment = false;
        inItem = false;
        inName = false;
      }
    }

    private static String tagName(String localName, String qName) {
      return localName != null && !localName.isEmpty() ? localName : qName;
    }
  }
}
