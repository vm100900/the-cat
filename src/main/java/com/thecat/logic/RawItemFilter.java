package com.thecat.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * "Raw items only" filter for the sleep prize wildcard. Pure Java on plain string ids, so it is unit tested on
 * synthetic recipes; {@code com.thecat.event.RawItemSource} feeds it the real crafting recipes, tags and creative tabs.
 *
 * <p><b>Graph.</b> Every crafting-table recipe adds an edge from each ingredient item (every alternative of every
 * slot; tags already expanded) to its result. Strongly connected components (SCCs) are computed with Tarjan.
 *
 * <p><b>Crafted vs raw.</b> A recipe is <i>external</i> to the result's SCC when every one of its slots can be filled
 * with an item outside that SCC (so it makes the item purely from other things: planks from logs, wool from string,
 * netherite ingot from scrap and gold). An SCC is <i>crafted</i> when some recipe producing any of its members is
 * external; then all its members are excluded (this also covers any cycle with no raw member, e.g. all wool colours).
 * Otherwise the SCC is <i>raw</i>: items with no recipe, items whose only recipes use themselves, and compression
 * cycles such as diamond/diamond block or iron nugget/ingot/block (a recipe that needs one in-SCC item plus outside
 * extras, like waxing a copper block with honeycomb, is not external because it cannot be made without the SCC).
 *
 * <p><b>Base unit</b> (exactly one item kept per raw SCC; see {@link #baseUnit}):
 * <ol>
 *   <li>a single-member SCC keeps that member;</li>
 *   <li>otherwise an <i>unpacked</i> member is one produced in a count greater than one by a recipe whose only
 *       in-SCC slot holds a different member (its <i>source</i>: ingot from block, nugget from ingot);
 *       the candidates are unpacked members with at least one source that is not itself unpacked
 *       (the biggest unit obtained by unpacking a storage block: ingot, not nugget; diamond, not block);</li>
 *   <li>ties, or no candidate: the member with the fewest crafting recipes producing it;</li>
 *   <li>final tie: the lexicographically smallest id.</li>
 * </ol>
 */
public final class RawItemFilter {
    /** One crafting recipe: each slot is the set of item ids that fit it (a tag slot is already expanded). */
    public record Recipe(List<Set<String>> slots, String result, int count) {
        public Recipe {
            slots = slots.stream().map(Set::copyOf).toList();
            if (count < 1) throw new IllegalArgumentException("count must be positive: " + count);
        }
    }

    /** The item tag whose members are always excluded (logs, woods, stripped variants, nether stems and hyphae). */
    public static final String LOG_TAG = "minecraft:logs";

    /** User-named exclusions: trivially made from the starting lava and water buckets. Add more ids here. */
    public static final Set<String> NAMED_EXCLUSIONS = Set.of(
        "minecraft:stone",       // lava flowing onto water
        "minecraft:cobblestone", // lava meeting flowing water
        "minecraft:obsidian",    // water onto a lava source
        "minecraft:rabbit_hide"); // user request: leather is the wildcard item instead (see INCLUDE_OVERRIDES)

    /**
     * Explicit includes: added to the final list even though a crafting recipe produces them (the crafting-recipe rule
     * itself is unchanged). Still subject to the survival-obtainable rule and never duplicated. Leather is craftable
     * from 4 rabbit hide but is obtainable directly (cows, horses and so on), and the user wants it in the pool.
     */
    public static final Set<String> INCLUDE_OVERRIDES = Set.of("minecraft:leather");

    /**
     * Items not obtainable in survival that may still sit in a normal creative tab (or that only make sense with
     * components a default stack lacks). Every id is documented in the report; absent ids are simply ignored.
     */
    public static final Set<String> NOT_SURVIVAL = Set.of(
        "minecraft:bedrock", "minecraft:reinforced_deepslate", "minecraft:end_portal_frame",
        "minecraft:spawner", "minecraft:trial_spawner", "minecraft:vault", "minecraft:budding_amethyst",
        "minecraft:farmland", "minecraft:dirt_path", "minecraft:chorus_plant", "minecraft:frogspawn",
        "minecraft:petrified_oak_slab", "minecraft:written_book", "minecraft:filled_map", "minecraft:knowledge_book",
        "minecraft:player_head", "minecraft:suspicious_sand", "minecraft:suspicious_gravel",
        "minecraft:potion", "minecraft:splash_potion", "minecraft:lingering_potion", "minecraft:tipped_arrow");
    /**
     * Results of crafting-table recipes the adapter cannot see: special recipes that publish no recipe display, so
     * their result is unknown from data (vanilla 26.3: FireworkStarRecipe and FireworkStarFadeRecipe make
     * firework_star; the other special recipes' results are crafted or excluded anyway). Treated as crafted.
     */
    public static final Set<String> SPECIAL_CRAFTED = Set.of("minecraft:firework_star");

    /** Id prefixes that are never survival items (infested stone variants drop nothing with silk touch). */
    public static final List<String> NOT_SURVIVAL_PREFIXES = List.of("minecraft:infested_");

    private RawItemFilter() {}

    /** True for ids in {@link #NOT_SURVIVAL} or starting with a {@link #NOT_SURVIVAL_PREFIXES} entry. */
    public static boolean isKnownNonSurvival(String id) {
        if (NOT_SURVIVAL.contains(id)) return true;
        for (String p : NOT_SURVIVAL_PREFIXES) if (id.startsWith(p)) return true;
        return false;
    }

    /** Expands a slot written as ids and {@code #tag} references using the given tag contents (unknown tag: empty). */
    public static Set<String> expand(Collection<String> idsOrTags, Map<String, Set<String>> tags) {
        Set<String> out = new LinkedHashSet<>();
        for (String s : idsOrTags) {
            if (s.startsWith("#")) out.addAll(tags.getOrDefault(s.substring(1), Set.of()));
            else out.add(s);
        }
        return out;
    }

    /**
     * The final wildcard list, sorted: base units of raw SCCs, restricted to {@code survivalItems}, minus
     * {@link #isKnownNonSurvival}, {@link #SPECIAL_CRAFTED}, {@code logTagMembers} and {@link #NAMED_EXCLUSIONS}.
     */
    public static List<String> select(Collection<String> allItems, Collection<Recipe> recipes,
                                      Set<String> survivalItems, Set<String> logTagMembers) {
        return select(allItems, recipes, survivalItems, logTagMembers, INCLUDE_OVERRIDES, NAMED_EXCLUSIONS);
    }

    /**
     * As above with explicit {@code includeOverrides} (added when in {@code survivalItems}, not known non-survival,
     * not special-crafted, not a log and not {@code excluded}; no duplicates) and {@code excluded} ids.
     */
    public static List<String> select(Collection<String> allItems, Collection<Recipe> recipes,
                                      Set<String> survivalItems, Set<String> logTagMembers,
                                      Set<String> includeOverrides, Set<String> excluded) {
        Set<String> out = new TreeSet<>();
        List<String> candidates = new ArrayList<>(rawBaseUnits(allItems, recipes));
        candidates.addAll(includeOverrides);
        for (String id : candidates) {
            if (!survivalItems.contains(id) || isKnownNonSurvival(id) || SPECIAL_CRAFTED.contains(id)) continue;
            if (logTagMembers.contains(id) || excluded.contains(id)) continue;
            out.add(id);
        }
        return List.copyOf(out);
    }

    /** One base unit per raw SCC over every item named in {@code allItems} or in a recipe; sorted. */
    public static List<String> rawBaseUnits(Collection<String> allItems, Collection<Recipe> recipes) {
        Set<String> nodes = new TreeSet<>(allItems);
        Map<String, Set<String>> edges = new HashMap<>();
        Map<String, List<Recipe>> producing = new HashMap<>();
        for (Recipe r : recipes) {
            nodes.add(r.result());
            producing.computeIfAbsent(r.result(), k -> new ArrayList<>()).add(r);
            for (Set<String> slot : r.slots()) for (String in : slot) {
                nodes.add(in);
                edges.computeIfAbsent(in, k -> new TreeSet<>()).add(r.result());
            }
        }
        Map<String, Integer> comp = new HashMap<>();
        List<List<String>> comps = tarjan(nodes, edges, comp);
        List<String> out = new ArrayList<>();
        for (int c = 0; c < comps.size(); c++) {
            List<String> members = comps.get(c);
            if (isCrafted(members, c, comp, producing)) continue;
            out.add(baseUnit(members, c, comp, producing));
        }
        out.sort(null);
        return List.copyOf(out);
    }

    private static boolean isCrafted(List<String> members, int c, Map<String, Integer> comp,
                                     Map<String, List<Recipe>> producing) {
        for (String m : members) for (Recipe r : producing.getOrDefault(m, List.of())) {
            boolean external = true;
            for (Set<String> slot : r.slots()) {
                boolean outside = false;
                for (String in : slot) if (comp.get(in) != c) { outside = true; break; }
                if (!outside) { external = false; break; }
            }
            if (external) return true;
        }
        return false;
    }

    /** The documented base-unit rule (class javadoc) for one raw SCC. */
    static String baseUnit(List<String> members, int c, Map<String, Integer> comp,
                           Map<String, List<Recipe>> producing) {
        if (members.size() == 1) return members.get(0);
        Map<String, Set<String>> sources = new HashMap<>();
        for (String m : members) for (Recipe r : producing.getOrDefault(m, List.of())) {
            if (r.count() <= 1) continue;
            Set<String> inSlotItems = null;
            int inSlots = 0;
            for (Set<String> slot : r.slots()) {
                Set<String> in = new HashSet<>();
                for (String s : slot) if (comp.get(s) == c) in.add(s);
                if (!in.isEmpty()) { inSlots++; inSlotItems = in; }
            }
            if (inSlots != 1) continue;
            for (String s : inSlotItems) if (!s.equals(m)) sources.computeIfAbsent(m, k -> new TreeSet<>()).add(s);
        }
        List<String> candidates = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : sources.entrySet())
            for (String src : e.getValue()) if (!sources.containsKey(src)) { candidates.add(e.getKey()); break; }
        if (candidates.isEmpty()) candidates = new ArrayList<>(members);
        candidates.sort((a, b) -> {
            int d = Integer.compare(producing.getOrDefault(a, List.of()).size(), producing.getOrDefault(b, List.of()).size());
            return d != 0 ? d : a.compareTo(b);
        });
        return candidates.get(0);
    }

    /** Iterative Tarjan SCC; fills {@code compOf} and returns the components (members sorted). */
    private static List<List<String>> tarjan(Set<String> nodes, Map<String, Set<String>> edges, Map<String, Integer> compOf) {
        Map<String, Integer> index = new HashMap<>(), low = new HashMap<>();
        Deque<String> stack = new ArrayDeque<>();
        Set<String> onStack = new HashSet<>();
        List<List<String>> comps = new ArrayList<>();
        int[] counter = {0};
        for (String start : nodes) {
            if (index.containsKey(start)) continue;
            Deque<Object[]> work = new ArrayDeque<>();
            work.push(new Object[]{start, new ArrayList<>(edges.getOrDefault(start, Set.of())).iterator()});
            index.put(start, counter[0]); low.put(start, counter[0]); counter[0]++;
            stack.push(start); onStack.add(start);
            while (!work.isEmpty()) {
                Object[] frame = work.peek();
                String v = (String) frame[0];
                @SuppressWarnings("unchecked") java.util.Iterator<String> it = (java.util.Iterator<String>) frame[1];
                if (it.hasNext()) {
                    String w = it.next();
                    if (!index.containsKey(w)) {
                        index.put(w, counter[0]); low.put(w, counter[0]); counter[0]++;
                        stack.push(w); onStack.add(w);
                        work.push(new Object[]{w, new ArrayList<>(edges.getOrDefault(w, Set.of())).iterator()});
                    } else if (onStack.contains(w)) {
                        low.put(v, Math.min(low.get(v), index.get(w)));
                    }
                } else {
                    work.pop();
                    if (!work.isEmpty()) {
                        String parent = (String) work.peek()[0];
                        low.put(parent, Math.min(low.get(parent), low.get(v)));
                    }
                    if (low.get(v).equals(index.get(v))) {
                        List<String> members = new ArrayList<>();
                        String w;
                        do { w = stack.pop(); onStack.remove(w); members.add(w); compOf.put(w, comps.size()); } while (!w.equals(v));
                        members.sort(null);
                        comps.add(members);
                    }
                }
            }
        }
        return comps;
    }
}
