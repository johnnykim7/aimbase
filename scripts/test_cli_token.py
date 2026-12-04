"""cli-token.py 의 토큰 고르기 시험(CR-216 TC-TOKWRAP-001, 002).

    cd scripts && python3 -m unittest test_cli_token
"""
import importlib.util
import os
import unittest

_spec = importlib.util.spec_from_file_location(
    "cli_token", os.path.join(os.path.dirname(os.path.abspath(__file__)), "cli-token.py"))
cli_token = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(cli_token)

HEAD = "sk-ant-oat01-" + "A1b2C3d4E5f6G7h8I9j0K1l2M3n4O5p6Q7r8S9t0U1v2W3x4Y5z6"
TAIL = "_-AbCdEfGhIjKlMnOpQrStUvWxYz0123456789abcdefgh-AA"
FULL = HEAD + TAIL


class ScreenTest(unittest.TestCase):
    """TC-TOKWRAP-001"""

    def test_wrapped_token_is_joined_first(self):
        screen = ("\x1b[2K\x1b[1G\x1b[32mYour OAuth token:\x1b[39m\r\n\r\n"
                  "  " + HEAD + "\x1b[1B\x1b[2K\x1b[1G  " + TAIL + "\r\n\r\n"
                  "Store this token securely. You won't be able to see it again.\r\n")
        self.assertEqual(cli_token.token_from_screen(screen), [FULL, HEAD])

    def test_token_followed_by_text_is_not_joined(self):
        screen = FULL + "\r\n\r\nStore this token securely.\r\n"
        self.assertEqual(cli_token.token_from_screen(screen), [FULL])

    def test_word_after_cursor_move_is_only_a_later_candidate(self):
        # 2026-11-16 에 토큰 뒤로 붙었던 「Store」 는 첫 후보가 아니게 확인에서 걸러진다
        screen = FULL + "\x1b[2B\x1b[1GStore\x1b[1C this token"
        self.assertEqual(cli_token.token_from_screen(screen), [FULL + "Store", FULL])

    def test_last_token_on_screen_wins(self):
        screen = "sk-ant-oat01-old old\r\n" + FULL + "\r\n"
        self.assertEqual(cli_token.token_from_screen(screen), [FULL])


class PasteTest(unittest.TestCase):
    """TC-TOKWRAP-002"""

    def test_two_pasted_lines_make_one_token(self):
        self.assertEqual(cli_token.pick_token(HEAD + "\n" + TAIL + "\n"), [FULL, HEAD])

    def test_bracketed_paste_marks_are_dropped(self):
        self.assertEqual(cli_token.pick_token("\x1b[200~" + HEAD + "\r" + TAIL + "\x1b[201~\n"), [FULL, HEAD])

    def test_no_token_gives_empty(self):
        self.assertEqual(cli_token.pick_token("\n"), [])
        self.assertEqual(cli_token.pick_token("hello world\n"), [])


class VerifyOrderTest(unittest.TestCase):

    def test_first_candidate_that_answers_is_used(self):
        tried = []

        def fake_verify(d, tok):
            tried.append(tok)
            return tok == HEAD, "ok" if tok == HEAD else "401"

        original = cli_token.verify
        cli_token.verify = fake_verify
        try:
            self.assertEqual(cli_token.first_verified("/tmp/x", [FULL, HEAD]), (HEAD, "ok"))
            self.assertEqual(tried, [FULL, HEAD])
            self.assertEqual(cli_token.first_verified("/tmp/x", []), ("", "(후보 없음)"))
        finally:
            cli_token.verify = original


if __name__ == "__main__":
    unittest.main()
