package io.github.mackle449.trimsgalore.client.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class KnowledgeSquaresTest {
	@Test
	void squaresCapAtPatternCount() {
		assertEquals(22, JournalBook.knowledgeSquares(Integer.MAX_VALUE, 22)); // creative: one full set
		assertEquals(18, JournalBook.knowledgeSquares(5, 22)); // survival below the cap: unchanged
		assertEquals(20, JournalBook.knowledgeSquares(20, 22));
		assertEquals(22, JournalBook.knowledgeSquares(22, 22));
		assertEquals(27, JournalBook.knowledgeSquares(Integer.MAX_VALUE, 40)); // layout cap
		assertEquals(15, JournalBook.knowledgeSquares(3, 15)); // 18 minimum never exceeds the count
	}
}
