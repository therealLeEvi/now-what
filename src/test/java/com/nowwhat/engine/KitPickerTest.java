package com.nowwhat.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.nowwhat.data.ActivityDatabase;
import com.nowwhat.data.TrainingMethodDatabase;
import com.nowwhat.model.KitSlot;
import com.nowwhat.model.PlayerState;
import com.nowwhat.model.Requirement;
import com.nowwhat.model.TrainingMethod;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.BeforeClass;
import org.junit.Test;

/** What a player is told to wear, against the kits that ship. */
public class KitPickerTest
{
	private static final List<String> COMBAT =
		Arrays.asList("ATTACK", "STRENGTH", "DEFENCE", "RANGED", "MAGIC", "HITPOINTS", "PRAYER");
	private static List<TrainingMethod> methods;
	private static ActivityDatabase activities;

	@BeforeClass
	public static void load() throws Exception
	{
		activities = new ActivityDatabase(new Gson());
		activities.load();
		TrainingMethodDatabase database = new TrainingMethodDatabase(new Gson());
		database.load(activities.getAllActivities());
		methods = database.getAllMethods();
	}

	private static PlayerState at(int level)
	{
		PlayerState state = new PlayerState();
		COMBAT.forEach(skill -> state.setSkillLevel(skill, level));
		state.setCombatLevel(Math.max(3, (int) (level * 1.24)));
		return state;
	}

	private static List<KitSlot> kit(String name)
	{
		return methods.stream().filter(method -> method.getName().startsWith(name))
			// "Nightmare Zone" is itself, and not the venator bow method there.
			.min(java.util.Comparator.comparingInt(method -> method.getName().length()))
			.orElseThrow(() -> new AssertionError(name)).getKitSlots();
	}

	private static List<String> wear(PlayerState state, String skill, String method)
	{
		return new KitPicker(state, skill, state.getSkillLevel(skill)).wear(kit(method));
	}

	@Test
	public void theWeaponFollowsTheLevel()
	{
		assertEquals("Iron scimitar", wear(at(1), "ATTACK", "Low-level").get(0));
		assertEquals("Mithril scimitar", wear(at(25), "ATTACK", "Sand or").get(0));
		assertEquals("Rune scimitar", wear(at(45), "ATTACK", "Sand or").get(0));
		assertEquals("Abyssal whip", wear(at(70), "ATTACK", "Sand or").get(0));
	}

	@Test
	public void aQuestItemWaitsForItsQuest()
	{
		PlayerState state = at(60);
		assertEquals("Rune scimitar", wear(state, "ATTACK", "Sand or").get(0));
		state.addCompletedQuest("Monkey Madness I");
		assertEquals("Dragon scimitar", wear(state, "ATTACK", "Sand or").get(0));
	}

	/** A whip has no Strength-only style, and the sword that has takes both hands. */
	@Test
	public void strengthGetsAWeaponThatTrainsIt()
	{
		List<String> worn = wear(at(70), "STRENGTH", "Sand or");
		assertEquals("Saradomin sword", worn.get(0));
		assertFalse(worn.toString(), worn.toString().contains("defender"));
		assertTrue(wear(at(70), "ATTACK", "Sand or").contains("Dragon defender"));
	}

	@Test
	public void aSetIsWornWholeOrNotAtAll()
	{
		PlayerState state = at(60);
		List<String> worn = wear(state, "STRENGTH", "Nightmare Zone");
		assertTrue(worn.toString(), worn.containsAll(Arrays.asList("Toktz-xil-ak", "Obsidian helmet",
			"Berserker necklace", "Obsidian platebody", "Obsidian platelegs")));

		state.setSkillLevel("DEFENCE", 59);
		worn = wear(state, "STRENGTH", "Nightmare Zone");
		assertFalse(worn.toString(), worn.toString().contains("Obsidian")
			|| worn.contains("Toktz-xil-ak") || worn.contains("Berserker necklace"));

		worn = wear(at(75), "STRENGTH", "Nightmare Zone");
		assertTrue(worn.toString(), worn.containsAll(Arrays.asList("Dual macuahuitl",
			"Blood Moon helm", "Blood Moon chestplate", "Blood Moon tassets")));
		assertFalse("the necklace only helps obsidian", worn.contains("Berserker necklace"));
	}

	@Test
	public void aFreePlayerIsOnlyShownFreeGear()
	{
		PlayerState state = at(70);
		state.setFreeToPlay(true);
		List<String> worn = wear(state, "ATTACK", "Giant spiders");
		assertEquals(Arrays.asList("Rune scimitar", "Rune kiteshield", "Rune full helm",
			"Amulet of strength", "Rune chainbody", "Rune platelegs"), worn);
		assertTrue(wear(state, "RANGED", "Moss giants").contains("Maple shortbow"));
	}

	@Test
	public void aLaterStepIsDressedForItsOwnLevel()
	{
		PlayerState state = at(60);
		assertEquals("Abyssal whip", new KitPicker(state, "ATTACK", 75).wear(kit("Sand or")).get(0));
	}

	@Test
	public void theNextUpgradeSaysWhatItTakes()
	{
		PlayerState state = at(68);
		state.addCompletedQuest("Monkey Madness I");
		List<String> next = new KitPicker(state, "ATTACK", 68).upgrades(kit("Sand or"));
		assertEquals("Abyssal whip (70 Attack)", next.get(0));
		assertTrue(next.toString(), next.size() <= 3);
	}

	@Test
	public void aSetIsOneUpgradeAndNothingAlreadyWearableIsNext()
	{
		String next = new KitPicker(at(70), "STRENGTH", 70).upgrades(kit("Nightmare Zone")).toString();
		assertTrue(next, next.contains(
			"Dual macuahuitl, Blood Moon helm, Blood Moon chestplate, Blood Moon tassets (75 Strength)"));
		assertFalse(next, next.contains("Amulet of strength"));
	}

	/** It stopped at 55, and someone training a little beside their work wants it all the way. */
	@Test
	public void theGemstoneCrabIsThereForMeleeUpTo99()
	{
		for (String skill : Arrays.asList("ATTACK", "STRENGTH", "DEFENCE"))
		{
			for (int level : new int[]{30, 55, 80, 98})
			{
				assertTrue(skill + " " + level, methods.stream().anyMatch(method ->
					method.getSkill().equals(skill) && method.getName().startsWith("Gemstone crab")
						&& method.getMinLevel() <= level && method.getMaxLevel() > level));
			}
		}
	}

	/** With no player to go by there is still an answer. */
	@Test
	public void nothingKnownStillGivesAWeapon()
	{
		assertEquals("Rune scimitar", new KitPicker(null, "ATTACK", 40).wear(kit("Sand or")).get(0));
	}

	/** At the level each method opens there has to be something in the player's hands. */
	@Test
	public void everyCombatMethodHasAWeaponWhenItOpens()
	{
		List<String> bare = new ArrayList<>();
		for (TrainingMethod method : methods)
		{
			if (method.getKit() == null)
			{
				continue;
			}
			PlayerState state = at(method.getMinLevel());
			for (String quest : Arrays.asList("Desert Treasure I", "Monkey Madness I", "Monkey Madness II"))
			{
				state.addCompletedQuest(quest);
			}
			KitSlot weapon = method.getKitSlots().get(0);
			List<String> worn = new KitPicker(state, method.getSkill(), method.getMinLevel())
				.wear(method.getKitSlots());
			if (!"weapon".equals(weapon.getSlot()) || worn.isEmpty() || weapon.getPieces().stream()
				.noneMatch(piece -> piece.getItems().get(0).equals(worn.get(0))))
			{
				bare.add(method.getSkill() + " " + method.getName() + ": " + worn);
			}
		}
		assertEquals("nothing to fight with", new ArrayList<>(), bare);
	}

	/** A quest or diary spelled wrong would hide its item for good, without a word. */
	@Test
	public void everythingAPieceNeedsExists()
	{
		Set<String> known = new HashSet<>();
		activities.getAllActivities().forEach(activity ->
		{
			known.add(activity.getId());
			known.add(activity.getName());
		});
		Set<String> unknown = new HashSet<>();
		for (TrainingMethod method : methods)
		{
			for (KitSlot slot : method.getKitSlots())
			{
				for (KitSlot.Piece piece : slot.getPieces())
				{
					for (Requirement need : piece.getNeeds())
					{
						boolean named = need.getType() == Requirement.Type.QUEST_COMPLETE
							|| need.getType() == Requirement.Type.DIARY_COMPLETE;
						if (named && known.stream().noneMatch(name -> name.equals(need.getValue())
							|| name.endsWith(need.getValue())))
						{
							unknown.add(piece.getItems() + " needs " + need.getValue());
						}
					}
				}
			}
		}
		assertEquals(new HashSet<>(), unknown);
	}
}
