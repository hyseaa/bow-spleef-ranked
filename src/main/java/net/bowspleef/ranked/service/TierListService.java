package net.bowspleef.ranked.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import net.bowspleef.ranked.dto.TierListRequest;
import net.bowspleef.ranked.dto.TierListResponse;
import net.bowspleef.ranked.dto.TierListRow;
import net.bowspleef.ranked.exception.TierListNotFoundException;
import net.bowspleef.ranked.mapper.TierListMapper;
import net.bowspleef.ranked.model.TierList;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntUnaryOperator;

/**
 * The tier lists posted from the Activity (spec 056), each under a code of 6 letters and digits, short enough to be
 * copied by hand: no 0/O nor 1/I/L, so that none is read for another.
 */
@Slf4j
@Service
public class TierListService {

    static final String CODE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    static final int CODE_LENGTH = 6;
    private static final int TRIES = 5;
    private static final TypeReference<List<TierListRow>> ROWS = new TypeReference<>() {};

    private final TierListMapper tierListMapper;
    private final ObjectMapper objectMapper;
    private final IntUnaryOperator random;

    @Autowired
    public TierListService(TierListMapper tierListMapper, ObjectMapper objectMapper) {
        this(tierListMapper, objectMapper, new SecureRandom()::nextInt);
    }

    TierListService(TierListMapper tierListMapper, ObjectMapper objectMapper, IntUnaryOperator random) {
        this.tierListMapper = tierListMapper;
        this.objectMapper = objectMapper;
        this.random = random;
    }

    @Transactional
    public TierListResponse create(TierListRequest request) {
        // a player is in one tier at most: the first one wins
        Set<UUID> seen = new HashSet<>();
        List<TierListRow> rows = request.rows().stream()
                .map(t -> new TierListRow(t.label().trim(), t.color().toLowerCase(Locale.ROOT),
                        t.items().stream().filter(seen::add).toList()))
                .toList();
        TierList tierList = new TierList();
        tierList.setName(request.name().trim());
        tierList.setAuthorDiscordId(request.authorDiscordId());
        tierList.setRowsJson(write(rows));
        for (int i = 0; i < TRIES; i++) {
            tierList.setCode(newCode());
            if (tierListMapper.insertIfFree(tierList) == 1) {
                log.info("Tier list created: code={}, name={}, author={}, players={}",
                        tierList.getCode(), tierList.getName(), tierList.getAuthorDiscordId(), seen.size());
                return new TierListResponse(tierList.getCode(), tierList.getName(), tierList.getAuthorDiscordId(),
                        rows, OffsetDateTime.now());
            }
            log.warn("Tier list code taken, drawing another: code={}", tierList.getCode());
        }
        throw new IllegalStateException("No free tier list code after " + TRIES + " tries");
    }

    @Transactional(readOnly = true)
    public TierListResponse get(String code) {
        String wanted = code.trim().toUpperCase(Locale.ROOT);
        TierList tierList = tierListMapper.findByCode(wanted).orElseThrow(() -> new TierListNotFoundException(wanted));
        return new TierListResponse(tierList.getCode(), tierList.getName(), tierList.getAuthorDiscordId(),
                read(tierList.getRowsJson()), tierList.getCreatedAt());
    }

    String newCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(CODE_ALPHABET.charAt(random.applyAsInt(CODE_ALPHABET.length())));
        }
        return code.toString();
    }

    private String write(List<TierListRow> rows) {
        try {
            return objectMapper.writeValueAsString(rows);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Tier list not written as JSON", e);
        }
    }

    private List<TierListRow> read(String json) {
        try {
            return objectMapper.readValue(json, ROWS);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Tier list stored as unreadable JSON", e);
        }
    }
}
