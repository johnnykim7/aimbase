"""이어 보내기의 소리 풀기를 목소리 견본 뒤에서 시작하게 한다(CR-259)."""

import mlx.core as mx


class VoiceDecoder:
    """
    mlx-audio 의 이어 보내기는 빈 상태에서 소리를 풀어 견본의 음색을 잇지 못하고 목소리가 떨린다.
    통째 생성은 견본을 앞에 붙여 풀고 그 부분을 잘라 낸다. 이어 보내기도 견본을 푼 뒤의 상태에서 시작하면 같은 소리가 난다.
    견본을 푸는 데 0.3초쯤 걸려 첫 소리가 늦어지므로 목소리마다 한 번만 풀고 그 상태를 되돌려 쓴다.
    """

    def __init__(self, decoder):
        self._decoder = decoder
        # mx.compile 로 감싼 디코더는 읽기만 이어 준다. 상태를 쓰려면 원본이 있어야 한다.
        self._module = decoder.reset_streaming_state.__self__
        self._states: dict = {}
        self._voice_id: str | None = None

    def __getattr__(self, name):
        return getattr(self._decoder, name)

    def __call__(self, *args, **kwargs):
        return self._decoder(*args, **kwargs)

    def has(self, voice_id: str) -> bool:
        return voice_id in self._states

    def learn(self, voice_id: str, ref_codes) -> None:
        self._module.reset_streaming_state()
        mx.eval(self._module.streaming_step(ref_codes))
        buffers = [
            (m, name, getattr(m, name))
            for _, m in self._module.named_modules()
            for name in ("_buffer", "_overflow")
            if getattr(m, name, None) is not None
        ]
        caches = [c.state for c in self._module._transformer_cache]
        mx.eval([b for _, _, b in buffers], caches)
        self._states[voice_id] = (buffers, caches)
        self._module.reset_streaming_state()

    def use(self, voice_id: str) -> None:
        self._voice_id = voice_id

    def reset_streaming_state(self) -> None:
        self._module.reset_streaming_state()
        if self._voice_id is None:
            return
        buffers, states = self._states[self._voice_id]
        for m, name, value in buffers:
            setattr(m, name, value)
        caches = self._module.pre_transformer.make_cache()
        for cache, (keys, values) in zip(caches, states):
            # 캐시는 배열을 제자리에서 고친다. 보관한 상태가 바뀌지 않게 새 배열로 준다.
            cache.state = (mx.array(keys), mx.array(values))
        self._module._transformer_cache = caches
