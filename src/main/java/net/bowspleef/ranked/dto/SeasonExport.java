package net.bowspleef.ranked.dto;

/** The export of a season's matches (spec 054): the CSV as UTF-8 bytes, its file name and its number of matches. */
public record SeasonExport(String fileName, long matchCount, byte[] csv) {}
