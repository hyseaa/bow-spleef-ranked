package net.bowspleef.ranked.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import net.bowspleef.ranked.AbstractIntegrationTest;
import net.bowspleef.ranked.dto.TierListRequest;
import net.bowspleef.ranked.dto.TierListResponse;
import net.bowspleef.ranked.dto.TierListRow;
import net.bowspleef.ranked.exception.TierListNotFoundException;
import net.bowspleef.ranked.mapper.TierListMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Spec 056: the tier lists kept in PostgreSQL under their code, through the real mapper. */
@Transactional
class TierListIntegrationTest extends AbstractIntegrationTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();

    @Autowired
    private TierListService service;
    @Autowired
    private TierListMapper mapper;
    @Autowired
    private ObjectMapper objectMapper;

    private static TierListRequest request() {
        return new TierListRequest(" Best spleefers ", "42", List.of(
                new TierListRow(" S ", "#FF7F7F", List.of(A)),
                new TierListRow("A", "#ffbf7f", List.of(B, A))));
    }

    @Test
    void aTierListIsReadBackByItsCode_REQ_056_10_REQ_056_12() {
        TierListResponse created = service.create(request());

        assertThat(created.code()).matches("^[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{6}$");
        TierListResponse read = service.get(created.code().toLowerCase());
        assertThat(read.name()).isEqualTo("Best spleefers");
        assertThat(read.authorDiscordId()).isEqualTo("42");
        // a player in one tier at most, the first; labels trimmed, colors in lower case
        assertThat(read.rows()).containsExactly(
                new TierListRow("S", "#ff7f7f", List.of(A)),
                new TierListRow("A", "#ffbf7f", List.of(B)));
        assertThat(read.createdAt()).isNotNull();
    }

    @Test
    void aTakenCodeIsDrawnAgain_REQ_056_10() {
        // the same draws first (code 222222), then another
        AtomicInteger calls = new AtomicInteger();
        TierListService drawn = new TierListService(mapper, objectMapper, n -> calls.getAndIncrement() < 12 ? 0 : 1);

        assertThat(drawn.create(request()).code()).isEqualTo("222222");
        assertThat(drawn.create(request()).code()).isEqualTo("333333");
    }

    @Test
    void anUnknownCodeIsNotFound_REQ_056_12() {
        assertThatThrownBy(() -> service.get("ZZZZZZ")).isInstanceOf(TierListNotFoundException.class);
    }
}
