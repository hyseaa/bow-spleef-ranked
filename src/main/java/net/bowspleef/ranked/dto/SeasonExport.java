package net.bowspleef.ranked.dto;

/** The export of a season (spec 054) and the name of its file. */
public record SeasonExport(String fileName, SeasonExportResponse body) {}
