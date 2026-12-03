package com.platform.llm.router;

import com.platform.config.PlatformSettingsService;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.LLMAdapterRegistry;
import com.platform.llm.adapter.LLMAdapter;
import com.platform.llm.model.LLMRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 모델 라우터 (PRD-125).
 *
 * <p>요청에 모델이 있으면 그 모델, 비었거나 "auto" 면 런타임 설정 {@code llm.default-model} 의 어댑터를 고른다.
 * 모델 이름은 설정에서만 읽는다(BIZ-312).
 */
@Component
public class ModelRouter {

    private static final Logger log = LoggerFactory.getLogger(ModelRouter.class);

    /** CR-213 BIZ-312: 기본 모델 호출이 실패했을 때 차례로 부를 예비 모델(쉼표 목록). */
    public static final String FALLBACK_MODELS_SETTING_KEY = "llm.fallback-models";

    private final LLMAdapterRegistry registry;
    private final PlatformSettingsService platformSettings;

    public ModelRouter(LLMAdapterRegistry registry, PlatformSettingsService platformSettings) {
        this.registry = registry;
        this.platformSettings = platformSettings;
    }

    /**
     * CR-175 BIZ-150: 연결도 모델도 정해지지 않았을 때 쓰는 모델. 위젯 설정 조회가 알려 주는 기본 모델과
     * 실제로 답하는 모델이 같아야 하므로 같은 런타임 설정을 읽는다.
     */
    private String defaultModel() {
        String model = platformSettings.getString(ConnectionAdapterFactory.DEFAULT_MODEL_SETTING_KEY, null);
        if (model == null || model.isBlank()) {
            throw new IllegalStateException("runtime setting "
                    + ConnectionAdapterFactory.DEFAULT_MODEL_SETTING_KEY + " is empty");
        }
        return model;
    }

    /** 요청에서 사용할 어댑터를 선택한다. 보내는 모델과 어댑터가 어긋나지 않도록 같은 이름으로 고른다. */
    public LLMAdapter route(LLMRequest request) {
        String model = resolveModelId(request.model());
        log.debug("Routing model: {}", model);
        return registry.getAdapter(model);
    }

    /**
     * model 문자열을 정규화한다. 비었거나 "auto" 면 런타임 설정 llm.default-model 이다.
     * 대화 요청은 이 값을 모델로 보내므로 실제로 답하는 모델도 이것이다.
     */
    public String resolveModelId(String model) {
        if (model == null || model.isBlank() || "auto".equalsIgnoreCase(model)) {
            return defaultModel();
        }
        return model;
    }

    /** 예비 모델 순서: 기본 모델, llm.fallback-models 순 (PRD-122). */
    public List<String> getFallbackChain() {
        List<String> chain = new ArrayList<>();
        chain.add(defaultModel());
        chain.addAll(platformSettings.getStringList(FALLBACK_MODELS_SETTING_KEY, List.of()));
        return chain;
    }
}
