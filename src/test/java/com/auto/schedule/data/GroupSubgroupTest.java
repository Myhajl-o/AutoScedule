package com.auto.schedule.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class GroupSubgroupTest {

  @Test
  public void parsesSubgroupFromGroupName() {
    assertEquals(1, GroupSubgroup.subgroupOf("ІП-25-1"));
    assertEquals(2, GroupSubgroup.subgroupOf("ІП-25-2"));
    assertEquals(6, GroupSubgroup.subgroupOf("Б-26-6"));
    assertEquals(3, GroupSubgroup.subgroupOf("АТ-25-3"));
  }

  @Test
  public void trailingLettersAfterSubgroupAreIgnored() {
    assertEquals(1, GroupSubgroup.subgroupOf("ІП-25-1К"));
    assertEquals(1, GroupSubgroup.subgroupOf("АТз-25-1К"));
    assertEquals(2, GroupSubgroup.subgroupOf("МНз-25-2К"));
    assertEquals(1, GroupSubgroup.subgroupOf("ІП-25-1К\n"));
  }

  @Test
  public void groupsWithoutExplicitSubgroupAreFirst() {
    assertEquals(1, GroupSubgroup.subgroupOf("А-C1-25"));
    assertEquals(1, GroupSubgroup.subgroupOf("Д-24"));
    assertEquals(1, GroupSubgroup.subgroupOf("ПТМСз-26-К"));
    assertEquals(0, GroupSubgroup.subgroupOf(" "));
    assertEquals(0, GroupSubgroup.subgroupOf(null));
  }

  @Test
  public void availableSubgroupsAreUniqueAndSorted() {
    List<String> groups = Arrays.asList(
        "ІП-25-2", "ІП-25-1", "ІП-25-1К", "ІП-25-3", "ІП-25-2");

    assertEquals(Arrays.asList(1, 2, 3), GroupSubgroup.availableSubgroups(groups));
    assertTrue(GroupSubgroup.availableSubgroups(Collections.<String>emptyList()).isEmpty());
    assertTrue(GroupSubgroup.availableSubgroups(null).isEmpty());
  }

  @Test
  public void subgroupLetterDoesNotSplitGroupIntoAnotherSubgroup() {
    List<String> groups = Arrays.asList(
        "АТз-25-1", "АТз-25-1К", "АТз-25-2");

    assertEquals(Arrays.asList("АТз-25-1", "АТз-25-1К"),
        GroupSubgroup.filterBySubgroup(groups, 1));
    assertEquals(Collections.singletonList("АТз-25-2"),
        GroupSubgroup.filterBySubgroup(groups, 2));
    assertEquals(groups, GroupSubgroup.filterBySubgroup(groups, 0));
    assertEquals(groups, GroupSubgroup.filterBySubgroup(groups, -1));
  }
}
