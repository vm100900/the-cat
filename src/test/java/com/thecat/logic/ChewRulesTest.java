package com.thecat.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChewRulesTest {
    @Test void softBreaksFasterThanDefault() {
        assertTrue(ChewRules.ticksToBreak("minecraft:dirt") < ChewRules.ticksToBreak("minecraft:stone"));
        assertTrue(ChewRules.ticksToBreak("minecraft:red_wool") < ChewRules.ticksToBreak("minecraft:stone"));
    }
    @Test void chewTimesAreTenTimesSlower() {
        assertEquals(10, ChewRules.CHEW_SLOWDOWN);
        for (String soft : new String[] {"minecraft:dirt", "minecraft:gravel", "minecraft:sand", "minecraft:white_wool"}) {
            assertEquals(400, ChewRules.ticksToBreak(soft), soft);
        }
        assertEquals(4000, ChewRules.ticksToBreak("minecraft:stone"));
        assertEquals(4000, ChewRules.ticksToBreak("minecraft:glass"));
    }
    @Test void obsidianIsImmune() {
        for (String id : new String[] {"minecraft:obsidian", "minecraft:crying_obsidian", "minecraft:bedrock",
                "minecraft:reinforced_deepslate"}) {
            assertEquals(Integer.MAX_VALUE, ChewRules.ticksToBreak(id), id);
        }
    }
    @Test void dogPenDirtTakesFiveMinutes() {
        assertEquals("thecat:dog_pen_dirt", ChewRules.PEN_DIRT_ID);
        assertEquals(6000, ChewRules.PEN_DIRT_TICKS);
        assertEquals(6000, ChewRules.ticksToBreak("thecat:dog_pen_dirt"));
        assertEquals(5 * 60 * 20, ChewRules.ticksToBreak(ChewRules.PEN_DIRT_ID), "5 minutes");
        assertTrue(ChewRules.ticksToBreak("thecat:dog_pen_dirt") > ChewRules.ticksToBreak("minecraft:dirt"));
        assertTrue(ChewRules.ticksToBreak("thecat:dog_pen_dirt") != Integer.MAX_VALUE, "chewable, not immune");
        // vanilla dirt and other mod-namespace ids are unchanged
        assertEquals(400, ChewRules.ticksToBreak("minecraft:dirt"));
        assertEquals(4000, ChewRules.ticksToBreak("thecat:something_else"));
    }
    /** Starter layout: dog hollow -> one dog pen dirt block -> open island air (no cube wall any more). */
    @Test void starterBreakoutArithmetic() {
        assertEquals(6000, ChewRules.ticksToBreak("thecat:dog_pen_dirt"));
        assertEquals(5 * 60 * 20, ChewRules.ticksToBreak("thecat:dog_pen_dirt"), "escape takes 5 minutes");
    }

    /** Every id the dog must never chew is immune; containers, signs and banners stay chewable at the default time. */
    @Test void immuneListCoversTechnicalAndProtectionBlocks() {
        for (String n : new String[] {"end_portal", "end_portal_frame", "end_gateway", "barrier", "command_block",
                "chain_command_block", "repeating_command_block", "structure_block", "structure_void", "jigsaw", "light",
                "spawner", "trial_spawner", "vault", "beacon", "bedrock", "obsidian", "crying_obsidian",
                "reinforced_deepslate", "respawn_anchor"}) {
            String id = "minecraft:" + n;
            assertTrue(ChewRules.isImmune(id), id);
            assertEquals(Integer.MAX_VALUE, ChewRules.ticksToBreak(id), id);
        }
        for (String n : new String[] {"chest", "barrel", "shulker_box", "red_shulker_box", "furnace", "hopper", "dropper",
                "dispenser", "lectern", "oak_sign", "white_banner", "grass_block", "oak_log", "oak_fence"}) {
            String id = "minecraft:" + n;
            assertFalse(ChewRules.isImmune(id), id);
            assertEquals(ChewRules.DEFAULT_TICKS, ChewRules.ticksToBreak(id), id);
        }
        assertEquals(ChewRules.SOFT_TICKS, ChewRules.ticksToBreak("minecraft:lime_wool"), "any _wool id is soft");
    }
}
