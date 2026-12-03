package net.bowspleef.ranked.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/** A player rated in a season, for its export (spec 054). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SeasonEloExportRow {
    private UUID uuid;
    private String name;
    private Integer elo;
}
