package com.auto.schedule.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.auto.schedule.constants.Constants;

import org.junit.Test;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.LinkedHashMap;
import java.util.Map;

public class ObjectListClientTest {

  @Test
  public void groupListRequestUsesExportCgiObjListXml() throws Exception {
    String url = new ObjectListClient().buildUrl(ObjectListClient.MODE_GROUP);

    assertTrue(url.startsWith(Constants.domen + "?"));
    Map<String, String> query = parseQuery(url);
    assertEquals("obj_list", query.get("req_type"));
    assertEquals("group", query.get("req_mode"));
    assertEquals("xml", query.get("req_format"));
    assertEquals("WINDOWS-1251", query.get("coding_mode"));
    assertFalse(query.containsKey("dep_name"));
  }

  @Test
  public void teacherListRequestUsesExportCgiObjListXml() throws Exception {
    String url = new ObjectListClient().buildUrl(ObjectListClient.MODE_TEACHER);

    assertTrue(url.startsWith(Constants.domen + "?"));
    Map<String, String> query = parseQuery(url);
    assertEquals("obj_list", query.get("req_type"));
    assertEquals("teacher", query.get("req_mode"));
    assertEquals("xml", query.get("req_format"));
    assertEquals("WINDOWS-1251", query.get("coding_mode"));
  }

  private static Map<String, String> parseQuery(String url) throws UnsupportedEncodingException {
    int question = url.indexOf('?');
    assertTrue(question >= 0);
    Map<String, String> result = new LinkedHashMap<>();
    for (String pair : url.substring(question + 1).split("&")) {
      String[] parts = pair.split("=", 2);
      String key = URLDecoder.decode(parts[0], "windows-1251");
      String value = parts.length > 1
          ? URLDecoder.decode(parts[1], "windows-1251")
          : "";
      result.put(key, value);
    }
    return result;
  }
}
