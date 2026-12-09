package com.platform.orchestrator;

import com.platform.attachment.AttachmentService;
import com.platform.llm.model.UnifiedMessage;
import com.platform.orchestrator.screen.ScreenTools;
import com.platform.service.PromptTemplateService;
import com.platform.tool.ToolFilterContext;
import com.platform.tool.builtin.DataQueryTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * CR-183: 대화 API 요청에만 붙는 두 가지를 정한다(T3-2 3.5, 3.6).
 *
 * <ul>
 *   <li>계산 도구(data_query)를 붙일지. CLI 는 대화 중간에 올린 파일도 써야 해서 대화 요청이면 붙이고,
 *       API 는 세션에 보관 중인 데이터 파일이 있을 때만 붙인다(BIZ-222).</li>
 *   <li>위젯이 그릴 수 있는 형식마다 테넌트 프롬프트 틀 widget.render.&lt;값&gt; 을 시스템 안내 끝에 덧붙인다(BIZ-223).</li>
 *   <li>CR-230: 화면 조작을 켠 위젯 스트림 대화에 화면 조작 도구 다섯과 안내 틀 widget.screen-actions 를 붙인다(BIZ-330).</li>
 * </ul>
 */
@Component
public class ChatFeatureSupport {

    private static final Logger log = LoggerFactory.getLogger(ChatFeatureSupport.class);

    static final String RENDER_TEMPLATE_PREFIX = "widget.render.";
    static final String ARTIFACT_OUT_TEMPLATE = "widget.artifact-out";
    static final String SCREEN_ACTIONS_TEMPLATE = "widget.screen-actions";

    private final AttachmentService attachments;
    private final PromptTemplateService templates;

    public ChatFeatureSupport(AttachmentService attachments, PromptTemplateService templates) {
        this.attachments = attachments;
        this.templates = templates;
    }

    /**
     * 계산 도구를 붙인 도구 고르기 맥락. 붙이지 않으면 요청의 것을 그대로 돌려준다.
     * CLI 연결도 데이터 파일이 있을 때만 붙인다. 대화 중에 처음 붙인 파일은 실행기가 통로 도구가 바뀐 것을 보고
     * CLI 를 다시 기동해 연다(CR-182 3.2.2).
     */
    public ToolFilterContext attachDataTools(ChatRequest request, String sessionId) {
        ToolFilterContext base = request.toolFilter();
        if (!request.dataTools() || sessionId == null || sessionId.isBlank()) return base;
        if (!attachments.hasActiveDataFile(sessionId)) return base;
        ToolFilterContext attached = ToolFilterContext.withAttached(base, List.of(DataQueryTool.NAME));
        return attached.attaches(DataQueryTool.NAME) ? attached : base;
    }

    /**
     * 도구를 끈 대화(actions_enabled=false)에서도 이 요청에 붙인 도구(계산 도구, 화면 조작 도구)만은 쓰게 한다.
     * 다른 도구는 하나도 싣지 않는다. 허용 목록이 비면 모든 도구가 열리므로 붙인 도구가 없으면 null 이다.
     */
    public static ToolFilterContext attachedOnly(ToolFilterContext attached) {
        if (attached == null || attached.attachedTools() == null || attached.attachedTools().isEmpty()) return null;
        List<String> tools = attached.attachedTools();
        return new ToolFilterContext(tools, attached.excludeTools(), null, null, null, null, tools);
    }

    /**
     * CR-230: 화면 조작을 켠 위젯 스트림 대화면 화면 조작 도구 다섯을 붙인 맥락. 앞서 붙인 도구는 그대로 둔다.
     * 열린 턴이 있어야 결과를 기다릴 수 있으므로 스트림 요청에만 붙인다.
     */
    public static ToolFilterContext attachScreenTools(ChatRequest request, ToolFilterContext filter, boolean stream) {
        if (!stream || !screenActions(request)) return filter;
        List<String> attached = new ArrayList<>(filter == null || filter.attachedTools() == null
                ? List.of() : filter.attachedTools());
        for (String name : ScreenTools.NAMES) {
            if (!attached.contains(name)) attached.add(name);
        }
        return ToolFilterContext.withAttached(filter, attached);
    }

    /** CR-230: 붙이는 앱이 화면 조작을 켠 위젯 요청인지. */
    public static boolean screenActions(ChatRequest request) {
        return request.widgetTurn() != null && request.widgetTurn().screenActions();
    }

    /** CR-230: 화면 조작 도구 가운데 하나라도 붙었는지. */
    public static boolean attachesScreen(ToolFilterContext filter) {
        return filter != null && ScreenTools.NAMES.stream().anyMatch(filter::attaches);
    }

    /**
     * CR-230: 화면 조작 도구를 붙인 대화면 그 쓰는 순서 안내(widget.screen-actions)를 시스템 안내 끝에 덧붙인다.
     * 틀이 없으면 도구 설명만으로 간다.
     */
    public List<UnifiedMessage> withScreenGuide(List<UnifiedMessage> messages, boolean applies) {
        if (!applies) return messages;
        String guide = templates.getTemplate(SCREEN_ACTIONS_TEMPLATE);
        if (guide == null || guide.isBlank()) {
            log.warn("Prompt template {} is missing; screen tools go with their descriptions only", SCREEN_ACTIONS_TEMPLATE);
            return messages;
        }
        return appendSystem(messages, List.of(guide.strip()));
    }

    public static boolean attachesDataQuery(ToolFilterContext filter) {
        return filter != null && filter.attaches(DataQueryTool.NAME);
    }

    /** 그릴 수 있는 형식의 안내 틀을 시스템 안내 끝에 덧붙인 메시지 목록. 없는 값과 겹친 값은 넘어간다. */
    public List<UnifiedMessage> withRenderGuides(List<UnifiedMessage> messages, List<String> features) {
        if (features == null || features.isEmpty()) return messages;
        List<String> guides = new ArrayList<>();
        for (String feature : new LinkedHashSet<>(features)) {
            String guide = templates.getTemplate(RENDER_TEMPLATE_PREFIX + feature);
            if (guide != null && !guide.isBlank()) guides.add(guide.strip());
        }
        if (guides.isEmpty()) return messages;
        return appendSystem(messages, guides);
    }

    /**
     * 어댑터가 시스템 메시지 글을 이어 붙이므로 앞에 빈 줄을 둔다.
     * 요청마다 새로 붙이는 안내라 이번 질문 몫으로 단다. 연결에 시스템 안내 대체값이 있는 CLI 실행기는 이 표시가 없는
     * 시스템 메시지를 보내지 않아, 표시 없이 붙이면 안내가 모델에 가지 않는다(CR-230 12/09 개발기 59).
     */
    private static List<UnifiedMessage> appendSystem(List<UnifiedMessage> messages, List<String> guides) {
        List<UnifiedMessage> out = new ArrayList<>(messages);
        int lastSystem = -1;
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).role() == UnifiedMessage.Role.SYSTEM) lastSystem = i;
        }
        String text = (lastSystem >= 0 ? "\n\n" : "") + String.join("\n\n", guides);
        out.add(lastSystem + 1, UnifiedMessage.turnScopedSystem(text));
        return out;
    }

    /**
     * CR-187: 실행기 연결 대화는 작업 폴더의 out/ 에 있는 파일만 대화 파일 카드가 된다(ArtifactService). 실행기가
     * 직접 만든 파일을 거기 두라는 안내를 이번 질문 바로 앞에 붙인다. 이번 질문 몫으로 붙여야 연결 시스템 프롬프트를
     * 따로 둔 실행기에도 가고, 이어지는 CLI 세션에서도 질문마다 간다(ClaudeCliWorker.writeUserMessages).
     *
     * @param applies 실행기 연결의 대화이고 세션 작업 폴더가 있을 때 true
     */
    public List<UnifiedMessage> withArtifactGuide(List<UnifiedMessage> messages, boolean applies) {
        if (!applies) return messages;
        int lastUser = -1;
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).role() == UnifiedMessage.Role.USER) {
                lastUser = i;
                break;
            }
        }
        if (lastUser < 0) return messages;
        String guide = templates.getTemplate(ARTIFACT_OUT_TEMPLATE);
        if (guide == null || guide.isBlank()) {
            log.warn("Prompt template {} is missing; runner-made files will not reach the chat", ARTIFACT_OUT_TEMPLATE);
            return messages;
        }
        List<UnifiedMessage> out = new ArrayList<>(messages);
        out.add(lastUser, UnifiedMessage.turnScopedSystem(guide.strip()));
        return out;
    }
}
