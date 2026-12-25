import unittest

import numpy as np
from PIL import Image

from scroll_stitch import same_frame, stitch

WIDTH, HEIGHT, TOP, BOTTOM = 120, 400, 40, 50


def screens(page: np.ndarray, offsets: list[int], top=TOP, bottom=BOTTOM) -> list[Image.Image]:
    rng = np.random.default_rng(7)
    header = rng.integers(0, 256, (top, WIDTH), dtype=np.uint8)
    footer = rng.integers(0, 256, (bottom, WIDTH), dtype=np.uint8)
    view = HEIGHT - top - bottom
    return [Image.fromarray(np.vstack([header, page[o:o + view], footer])).convert("RGB") for o in offsets]


class StitchTest(unittest.TestCase):
    def setUp(self):
        self.page = np.random.default_rng(1).integers(0, 256, (900, WIDTH), dtype=np.uint8)

    def body(self, image, top=TOP, bottom=BOTTOM):
        gray = np.asarray(image.convert("L"))
        return gray[top:gray.shape[0] - bottom]

    def test_fixed_bars_appear_once_and_page_is_continuous(self):
        shots = screens(self.page, [0, 170, 333, 500, 590])
        out = stitch(shots)
        self.assertEqual(out.height, TOP + 900 + BOTTOM)
        np.testing.assert_array_equal(self.body(out), self.page)

    def test_page_without_fixed_bars(self):
        out = stitch(screens(self.page, [0, 200, 400, 500], 0, 0))
        np.testing.assert_array_equal(self.body(out, 0, 0), self.page)

    def test_blank_gaps_between_cards(self):
        for start in range(0, 900, 90):
            self.page[start + 50:start + 90] = 250
        out = stitch(screens(self.page, [0, 155, 310, 465, 590]))
        np.testing.assert_array_equal(self.body(out), self.page)

    def test_unrelated_screens_are_rejected(self):
        other = np.random.default_rng(2).integers(0, 256, (900, WIDTH), dtype=np.uint8)
        with self.assertRaises(ValueError):
            stitch(screens(self.page, [0]) + screens(other, [0]))

    def test_same_frame(self):
        a, b = screens(self.page, [0, 100])
        self.assertTrue(same_frame(a, a.copy()))
        self.assertFalse(same_frame(a, b))


if __name__ == "__main__":
    unittest.main()
