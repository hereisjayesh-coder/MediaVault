"""Offline tests: execute only pure caption helpers, no yt-dlp import/network/file retrieval."""
import ast
from pathlib import Path
import unittest

source = Path(__file__).parents[1] / 'core/extractor-ytdlp/src/main/python/mediavault_ytdlp.py'
tree = ast.parse(source.read_text(encoding='utf-8'))
nodes = [node for node in tree.body if isinstance(node, ast.FunctionDef) and node.name in
         ('_choose_authored_subtitle', '_validate_caption_bytes')]
namespace = {}
exec(compile(ast.Module(body=nodes, type_ignores=[]), str(source), 'exec'), namespace)
choose = namespace['_choose_authored_subtitle']
validate = namespace['_validate_caption_bytes']

class CaptionTests(unittest.TestCase):
    def test_explicit_language_and_vtt_preference(self):
        srt = dict(ext='srt', url='https://example.test/a.srt')
        vtt = dict(ext='vtt', url='https://example.test/a.vtt')
        self.assertEqual(vtt, choose({'subtitles': {'hi': [srt, vtt]}}, 'hi'))
    def test_no_auto_caption_or_other_language_fallback(self):
        with self.assertRaises(ValueError):
            choose({'automatic_captions': {'en': [dict(ext='vtt', url='https://example.test')]},
                    'subtitles': {'hi': [dict(ext='vtt', url='https://example.test')]}}, 'en')
    def test_rejects_non_https_and_unsupported_format(self):
        with self.assertRaises(ValueError):
            choose({'subtitles': {'en': [dict(ext='vtt', url='file:///private'), dict(ext='json3', url='https://example.test')]}}, 'en')
    def test_accepts_real_vtt_and_srt_timing(self):
        self.assertIn('Hello', validate(b'WEBVTT\n\n00:00.000 --> 00:02.000\nHello', 'vtt'))
        self.assertIn('Hello', validate(b'1\n00:00:00,000 --> 00:00:02,000\nHello', 'srt'))
    def test_rejects_html_empty_and_oversize(self):
        for data in (b'', b'<html>error</html>', b'x' * (2 * 1024 * 1024 + 1)):
            with self.assertRaises(ValueError): validate(data, 'vtt')

if __name__ == '__main__': unittest.main()
