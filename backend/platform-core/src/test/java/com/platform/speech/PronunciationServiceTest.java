package com.platform.speech;

import com.platform.config.PlatformSettingsService;
import com.platform.domain.PronunciationEntity;
import com.platform.repository.PronunciationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataRetrievalFailureException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-261: 발음 사전(BIZ-396, TC-TTS-267 ~ 272). */
class PronunciationServiceTest {

    private static final String VOICES = "[{\"id\":\"ko-female-01\",\"label\":\"여성 1\",\"openai_voice\":\"nova\",\"default\":true}]";

    private final PronunciationRepository repository = mock(PronunciationRepository.class);
    private final PronunciationService service = new PronunciationService(repository);
    private final LocalTtsService local = mock(LocalTtsService.class);
    private final OpenAiTtsService openai = mock(OpenAiTtsService.class);

    private enum Path { WHOLE, STREAM }

    @ParameterizedTest(name = "TC-TTS-271 {0}")
    @EnumSource(Path.class)
    void 전체_합성과_스트리밍_합성이_같은_글을_보낸다(Path path) {
        givenDictionary("3PL", "쓰리피엘");
        speak(path, "3PL은 2026-10-31", "ko-female-01");
        assertLocalReceived(path, "쓰리피엘은 2026년 10월 31일");
    }

    @Test
    @DisplayName("TC-TTS-267 목록 밖 목소리는 글을 바꾸지 않는다")
    void 목록_밖_목소리() {
        givenDictionary("3PL", "쓰리피엘");
        when(openai.synthesize(any(), any(), any(), any())).thenReturn(new OpenAiTtsService.Result(200, new byte[0]));
        router().synthesize("3PL 3건", null, "nova", null);
        verify(openai).synthesize(eq("3PL 3건"), any(), eq("nova"), any());
    }

    @Test
    @DisplayName("TC-TTS-268 발음 사전을 읽지 못해도 날짜를 바꿔 합성한다")
    void 사전을_읽다_실패() {
        when(repository.findAll()).thenThrow(new DataRetrievalFailureException("down"));
        speak(Path.WHOLE, "3PL 2026-10-31", "ko-female-01");
        assertLocalReceived(Path.WHOLE, "3PL 2026년 10월 31일");
    }

    @Test
    @DisplayName("TC-TTS-270 발음을 삭제하면 다음 합성부터 원래 글로 보낸다")
    void 삭제한_뒤() {
        PronunciationEntity saved = entity("3PL", "쓰리피엘");
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.of(saved));
        when(repository.findAll()).thenReturn(List.of(saved)).thenReturn(List.of());

        speak(Path.WHOLE, "3PL", "ko-female-01");
        service.delete(id);
        speak(Path.WHOLE, "3PL", "ko-female-01");

        verify(repository).delete(saved);
        assertLocalReceived(Path.WHOLE, "쓰리피엘");
        assertLocalReceived(Path.WHOLE, "3PL");
    }

    @Test
    @DisplayName("TC-TTS-272 빈 값과 긴 값은 400, 이미 있는 표기는 409, 없는 id 는 404")
    void 등록_거절() {
        assertRejected(() -> service.create("  ", "쓰리피엘"), 400, PronunciationException.INVALID);
        assertRejected(() -> service.create("3PL", null), 400, PronunciationException.INVALID);
        assertRejected(() -> service.create("가".repeat(51), "가"), 400, PronunciationException.INVALID);
        assertRejected(() -> service.create("가", "가".repeat(101)), 400, PronunciationException.INVALID);
        verify(repository, never()).saveAndFlush(any());

        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uq_pronunciations_term"));
        assertRejected(() -> service.create("3pl", "쓰리피엘"), 409, PronunciationException.DUPLICATE);

        UUID missing = UUID.randomUUID();
        assertRejected(() -> service.update(missing, "3PL", "쓰리피엘"), 404, PronunciationException.NOT_FOUND);
        assertRejected(() -> service.delete(missing), 404, PronunciationException.NOT_FOUND);
    }

    @Test
    @DisplayName("앞뒤 공백을 빼고 저장한다")
    void 공백을_뺀다() {
        when(repository.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        PronunciationEntity saved = service.create(" 3PL ", " 쓰리피엘 ");
        assertThat(saved.getTerm()).isEqualTo("3PL");
        assertThat(saved.getSpoken()).isEqualTo("쓰리피엘");
    }

    private void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, int status, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(PronunciationException.class, e -> {
            assertThat(e.getStatus().value()).isEqualTo(status);
            assertThat(e.getMessage()).isEqualTo(code);
        });
    }

    private void givenDictionary(String term, String spoken) {
        when(repository.findAll()).thenReturn(List.of(entity(term, spoken)));
    }

    private static PronunciationEntity entity(String term, String spoken) {
        PronunciationEntity e = new PronunciationEntity();
        e.setTerm(term);
        e.setSpoken(spoken);
        return e;
    }

    private void speak(Path path, String text, String voice) {
        if (path == Path.WHOLE) router().synthesize(text, null, voice, null);
        else router().openStream(text, null, voice, null, null);
    }

    private void assertLocalReceived(Path path, String text) {
        if (path == Path.WHOLE) verify(local).synthesize(eq(text), eq("ko-female-01"), anyDouble(), any());
        else verify(local).openStream(eq(text), eq("ko-female-01"), anyDouble(), any());
    }

    private TtsServiceRouter router() {
        PlatformSettingsService settings = mock(PlatformSettingsService.class);
        when(settings.getString(anyString(), any())).thenAnswer(inv ->
                TtsVoiceCatalog.KEY_VOICES.equals(inv.getArgument(0)) ? VOICES : inv.getArgument(1));
        return new TtsServiceRouter(local, openai, new TtsVoiceCatalog(settings), settings, service);
    }
}
