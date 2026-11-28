package com.nowwhat.data;

import static org.junit.Assert.assertEquals;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class KillCountsTest
{
	private static final Map<String, Integer> SAVED = new HashMap<>();

	static
	{
		SAVED.put("zulrah", 412);
		SAVED.put("tzkal-zuk", 3);
		SAVED.put("dagannoth rex", 100);
		SAVED.put("dagannoth prime", 40);
		SAVED.put("gauntlet", 5);
		SAVED.put("corrupted gauntlet", 60);
		SAVED.put("vorkath", 0);
	}

	@Test
	public void aFightIsFoundUnderItsOwnNameWhateverTheCapitals()
	{
		assertEquals(412, KillCounts.lookUp("Zulrah", SAVED::get));
	}

	@Test
	public void aFightTheGameCountsUnderAnotherNameIsStillFound()
	{
		assertEquals(3, KillCounts.lookUp("The Inferno", SAVED::get));
	}

	@Test
	public void aFightThatIsSeveralCountsAddsThem()
	{
		assertEquals(140, KillCounts.lookUp("Dagannoth Kings", SAVED::get));
		assertEquals(65, KillCounts.lookUp("The Gauntlet", SAVED::get));
	}

	@Test
	public void noRecordIsUnknownRatherThanZero()
	{
		assertEquals(-1, KillCounts.lookUp("Nex", SAVED::get));
		assertEquals(-1, KillCounts.lookUp("Vorkath", SAVED::get));
	}
}
