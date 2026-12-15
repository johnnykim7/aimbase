-- CR-247: 회의 듣기와 목소리 특징값 런타임 설정(PRD-701 ~ 703, BIZ-361 ~ 366).
-- ON CONFLICT DO NOTHING: 운영에서 바꾼 값은 덮지 않는다.

INSERT INTO global_config (config_key, config_value, description, is_encrypted, updated_by, updated_at)
VALUES
    ('meeting.stream.enabled', 'true', '회의 듣기 사용 (CR-247, PRD-701)', false, 'system', NOW()),
    ('meeting.stream.max-concurrent', '2', '서버 전체 동시 회의 수 (CR-247, BIZ-362)', false, 'system', NOW()),
    ('meeting.stream.max-seconds', '10800', '회의 연결 하나의 최대 길이 초 (CR-247, BIZ-362)', false, 'system', NOW()),
    ('meeting.stream.resume-seconds', '300', '끊긴 회의의 말한 사람 정보를 두는 초 (CR-247, BIZ-363)', false, 'system', NOW()),
    ('meeting.stream.connect-timeout-seconds', '30', '받아쓰기 서버가 준비될 때까지 기다리는 초 (CR-247)', false, 'system', NOW()),
    ('meeting.stream.final-timeout-seconds', '30', 'end 뒤 마지막 글을 기다리는 초 (CR-247)', false, 'system', NOW()),
    ('meeting.stream.ping-seconds', '15', '회의 연결에 ping 을 보내는 간격 초 (CR-247)', false, 'system', NOW()),
    ('meeting.stream.idle-timeout-seconds', '30', '이 동안 소비앱 쪽에서 아무것도 오지 않으면 끊긴 것으로 보고 닫는 초 (CR-247)', false, 'system', NOW()),
    ('meeting.speaker.same-threshold', '0.60', '같은 말한 사람으로 보는 목소리 가까움 하한 (CR-247, BIZ-365)', false, 'system', NOW()),
    ('meeting.speaker.person-threshold', '0.50', '등록 목소리로 보는 가까움 하한 (CR-247, BIZ-365)', false, 'system', NOW()),
    ('meeting.speaker.min-segment-ms', '1000', '이보다 짧은 마디는 앞 마디의 말한 사람을 잇는 ms (CR-247, BIZ-365)', false, 'system', NOW()),
    ('speaker.enroll.min-speech-seconds', '8', '목소리 특징값 만들기의 최소 말소리 초 (CR-247, BIZ-366)', false, 'system', NOW()),
    ('speaker.enroll.max-file-mb', '25', '목소리 특징값 만들기 파일 상한 MB (CR-247, BIZ-366)', false, 'system', NOW()),
    ('speaker.enroll.timeout-seconds', '120', '목소리 특징값 만들기에서 받아쓰기 서버 답을 기다리는 초 (CR-247)', false, 'system', NOW())
ON CONFLICT (config_key) DO NOTHING;
