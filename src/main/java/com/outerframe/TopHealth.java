package com.outerframe;

import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.ParamID;
import net.runelite.api.Player;
import net.runelite.api.WorldView;
import net.runelite.api.gameval.InterfaceID.HpbarHud;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.NPCManager;
import net.runelite.client.util.Text;

/** Read-only snapshots of the game's primary boss bar and the player's opponent. */
final class TopHealth
{
    // 13 game ticks, about 7.8 seconds. Each bar has its own deadline.
    private static final int HOLD_TICKS = Math.round(8_000f / Constants.GAME_TICK_LENGTH);

    static final class Entry
    {
        final String name;
        final int hp, max, percent;
        final boolean estimated;

        Entry(String name, int hp, int max, int percent, boolean estimated)
        {
            this.name = name;
            this.hp = hp;
            this.max = max;
            this.percent = percent;
            this.estimated = estimated;
        }
    }

    private final class Bar
    {
        private Entry last;
        private long expires;

        Entry visible()
        {
            return tick < expires ? last : null;
        }

        void clear()
        {
            last = null;
            expires = 0;
        }

        void record(Entry reading, boolean killed)
        {
            // Death can arrive on the tick the overhead bar disappears.
            if (killed && (reading != null || visible() != null))
            {
                Entry source = reading != null ? reading : last;
                reading = new Entry(source.name, 0, source.max, 0, false);
            }
            // OSRS may leave the same zero in the widget for many ticks.
            // Keep the expired zero until a fresh reading or a change of actor.
            if (reading == null || (reading.percent == 0 && last != null && last.percent == 0))
            {
                return;
            }
            last = reading;
            expires = tick + HOLD_TICKS;
        }
    }

    // A kill keeps its original deadline and snapshot even after the NPC despawns.
    private static final class Kill
    {
        final Actor actor;
        final Entry entry;
        final long expires;

        Kill(Actor actor, Entry entry, long expires)
        {
            this.actor = actor;
            this.entry = entry;
            this.expires = expires;
        }
    }

    private final Client client;
    private final NPCManager npcManager;
    private final Bar boss = new Bar();
    private final Bar target = new Bar();
    private final Kill[] history = new Kill[2];
    private long tick;
    private boolean targetWasAdd;
    private int lastBossId = -1;
    private int ambiguousDisabledId = -1;
    private NPC bossActor;
    private Widget nativeBar;
    private Actor lastOpponent;
    private Actor lastInteraction;
    private Actor pendingDeath;
    private int deathForm = -1;
    private Entry deathReading;
    private int lastForm = -1;

    TopHealth(Client client, NPCManager npcManager)
    {
        this.client = client;
        this.npcManager = npcManager;
    }

    Entry boss()
    {
        return boss.visible();
    }

    // A held reading, overhead estimate or widget from an earlier interface
    // must never hide the game's bar. Scripts can change it between game ticks.
    boolean canReplaceNative()
    {
        Entry shown = boss.visible();
        if (nativeBar == null || shown == null || shown.estimated
            || shown.hp > shown.max
            || client.getWidget(HpbarHud.HP) != nativeBar || nativeBar.isHidden()
            || client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS) != 1
            || client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED) != 0
            || client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC) != lastBossId
            || client.getVarbitValue(VarbitID.HPBAR_HUD_HP) != shown.hp
            || client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP) != shown.max)
        {
            return false;
        }
        Player player = client.getLocalPlayer();
        if (player == null) return false;
        if (isVanguard(formId(player.getInteracting()))) return false;
        Widget title = client.getWidget(HpbarHud.CREATURE_NAME);
        String label = title == null || title.isHidden() ? "" : clean(title.getText());
        if (lastBossId > 0) return label.isEmpty() || shown.name.equals(label);

        // Script 2103 uses the HUD title when the game supplies no NPC ID.
        // The same live widget and both HP values were verified above. Its
        // identity does not depend on the player attacking it or an add.
        return lastBossId == -1 && !label.isEmpty() && shown.name.equals(label);
    }

    Entry target()
    {
        return target.visible();
    }

    Entry previous(int index)
    {
        Kill kill = history[index];
        return kill != null && tick < kill.expires ? kill.entry : null;
    }

    // A one-hit opponent can be selected and cleared between two GameTicks.
    // Remember the interaction for death attribution, without moving a visible bar.
    void onInteraction(Actor actor)
    {
        lastInteraction = actor;
    }

    void onDeath(Actor actor)
    {
        if (actor == null) return;
        Player player = client.getLocalPlayer();
        if (actor == lastOpponent || actor == lastInteraction || actor == bossActor
            || player != null && actor == player.getInteracting())
        {
            pendingDeath = actor;
            deathForm = formId(actor);
            deathReading = readTarget(actor, true);
        }
    }

    void clear()
    {
        clearBoss();
        history[0] = history[1] = null;
        clearTarget();
        lastInteraction = null;
        pendingDeath = null;
        deathForm = -1;
        deathReading = null;
    }

    private void clearBoss()
    {
        nativeBar = null;
        boss.clear();
        lastBossId = -1;
        ambiguousDisabledId = -1;
        bossActor = null;
    }

    private void clearTarget()
    {
        target.clear();
        lastOpponent = null;
        lastForm = -1;
        targetWasAdd = false;
    }

    private void showTarget(Actor next, Entry reading, boolean inBossFight)
    {
        if (next != lastOpponent)
        {
            for (Kill kill : history)
            {
                if (kill != null && kill.actor == next) return;
            }
            // Merely clicking an NPC must not displace a kill before we have HP.
            if (reading == null)
            {
                if (target.last != null && target.last.percent > 0) clearTarget();
                return;
            }
            if (!inBossFight && !targetWasAdd && lastOpponent instanceof NPC
                && target.visible() != null && target.last.percent == 0)
            {
                history[1] = history[0];
                history[0] = new Kill(lastOpponent, target.last, target.expires);
            }
            clearTarget();
            lastOpponent = next;
            lastForm = formId(next);
            targetWasAdd = inBossFight;
        }
        target.record(reading, false);
    }

    void update()
    {
        Player player = client.getLocalPlayer();
        if (player == null)
        {
            clear();
            return;
        }
        tick++;
        Actor actor = player.getInteracting();
        lastInteraction = actor;
        Actor death = pendingDeath;
        Entry killed = deathReading;
        int killedForm = deathForm;
        pendingDeath = null;
        deathReading = null;
        deathForm = -1;

        boolean inBossFight = updateBoss(player, actor, death, killed, killedForm);
        Actor opponent = isBoss(actor, inBossFight) ? null : actor;
        if (isBrutus(killedForm) || isVanguard(killedForm) || isBoss(death, inBossFight)) death = null;
        if (inBossFight)
        {
            history[0] = history[1] = null;
            if (isBoss(lastOpponent, true) || (!targetWasAdd && lastOpponent != opponent)) clearTarget();
            targetWasAdd = true;
        }
        else
        {
            // Retain identity while the player is still interacting with an old corpse.
            for (int i = 0; i < history.length; i++)
            {
                Kill kill = history[i];
                if (kill == null) continue;
                if (tick >= kill.expires && kill.actor != actor && kill.actor != death) history[i] = null;
            }
        }

        // A valid new form can replace a live target. Losing an NPC definition
        // during despawn must never erase its last zero or its death event.
        if (opponent != null && opponent == lastOpponent && opponent != death
            && formId(opponent) >= 0 && formId(opponent) != lastForm && !dead(opponent))
        {
            clearTarget();
        }

        // Resolve the outgoing kill before accepting a new reading. This also
        // handles an add dying on the tick the player returns to the boss.
        if (lastOpponent != null && (death == lastOpponent || dead(lastOpponent)))
        {
            target.record(death == lastOpponent ? killed : null, true);
        }
        if (death != null && death != lastOpponent && killed != null)
        {
            showTarget(death, killed, inBossFight);
        }
        if (opponent != null && opponent != death)
        {
            // Freeze the death snapshot through stale overhead readings.
            if (opponent != lastOpponent || target.last == null || target.last.percent != 0)
            {
                showTarget(opponent, readTarget(opponent, opponent.isDead()), inBossFight);
            }
        }
        else if (target.visible() == null && actor != lastOpponent)
        {
            clearTarget();
        }
    }

    private boolean updateBoss(Player player, Actor actor, Actor death, Entry killed, int killedForm)
    {
        nativeBar = null;
        int id = client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC);
        if (isVanguard(formId(actor)) || isVanguard(killedForm)
            || (isVanguard(id) && client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS) == 1))
        {
            updateVanguard(id, actor, death, killedForm);
            return true;
        }
        Entry current = readBoss(id, player, actor);
        if (current == null)
        {
            // A disabled or late HUD need not demote a known boss to a regular
            // target. Prefer native HP and otherwise use only observed overhead HP.
            if (isBrutus(killedForm))
            {
                bossActor = (NPC) death;
                id = killedForm;
                current = killed;
            }
            else if (actor instanceof NPC && (isBrutus(formId(actor))
                || (client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS) == 1 && id > 0 && matches((NPC) actor, id))))
            {
                id = formId(actor);
                // After a confirmed death the overhead can still show its old
                // positive ratio. A fresh spawn or a new form can show HP again.
                boolean spent = actor == bossActor && id == lastBossId && boss.last != null && boss.last.percent == 0;
                bossActor = (NPC) actor;
                if (!spent) current = readTarget(actor, actor == death || dead(actor));
            }
        }
        if (current != null && id != lastBossId)
        {
            boss.clear();
            lastBossId = id;
        }
        boolean died = bossActor != null && (death == bossActor || dead(bossActor));
        boss.record(current, current == null && died);
        if (boss.visible() == null && actor != bossActor) bossActor = null;
        return boss.visible() != null || current != null;
    }

    private boolean isBoss(Actor actor, boolean inBossFight)
    {
        if (!(actor instanceof NPC)) return false;
        int id = formId(actor);
        if (actor == bossActor || isBrutus(id) || isVanguard(id)) return true;
        if (!inBossFight) return false;
        // A one-hit death can arrive after the current target has cleared.
        // Only use a name for a live HUD reading, never for a held entry.
        if (lastBossId == -1)
        {
            return nativeBar != null && boss.last != null && matchesTitle((NPC) actor, boss.last.name);
        }
        return matches((NPC) actor, lastBossId);
    }

    private static String vanguardName(int id)
    {
        switch (id)
        {
            case NpcID.RAIDS_VANGUARD_MELEE: return "Melee Vanguard";
            case NpcID.RAIDS_VANGUARD_RANGED: return "Ranged Vanguard";
            case NpcID.RAIDS_VANGUARD_MAGIC: return "Magic Vanguard";
            default: return null;
        }
    }

    private static boolean isVanguard(int id)
    {
        return id == NpcID.RAIDS_VANGUARD_DORMANT || id == NpcID.RAIDS_VANGUARD_WALKING
            || vanguardName(id) != null;
    }

    // The native encounter display stays intact. Never assign the other
    // Vanguards' readings to our selected one, even for a single tick.
    private void updateVanguard(int nativeId, Actor actor, Actor death, int killedForm)
    {
        int id = formId(actor);
        if (!isVanguard(id) && isVanguard(killedForm))
        {
            actor = death;
            id = killedForm;
        }
        if (!isVanguard(id))
        {
            // No new selection. Hold the previous reading without refreshing it.
            if (nativeId != lastBossId || (formId(bossActor) >= 0 && formId(bossActor) != lastBossId))
            {
                clearBoss();
            }
            else boss.record(null, dead(bossActor));
            return;
        }
        if (id != lastBossId || actor != bossActor) clearBoss();
        String name = vanguardName(id);
        if (name == null) return; // The shared walking and dormant forms are ambiguous.
        bossActor = (NPC) actor;
        lastBossId = id;
        if (boss.last != null && boss.last.percent == 0) return;
        if (actor == death || dead(actor))
        {
            boss.record(new Entry(name, 0, boss.last == null ? -1 : boss.last.max, 0, false), false);
            return;
        }
        Widget bar = client.getWidget(HpbarHud.HP);
        Widget title = client.getWidget(HpbarHud.CREATURE_NAME);
        String label = title == null || title.isHidden() ? "" : clean(title.getText());
        boolean individual = label.isEmpty() || "Vanguard".equalsIgnoreCase(label) || name.equalsIgnoreCase(label);
        if (nativeId == id && individual && bar != null && !bar.isHidden()
            && client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS) == 1
            && client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED) == 0)
        {
            int hp = client.getVarbitValue(VarbitID.HPBAR_HUD_HP);
            int max = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
            if (max > 0 && hp >= 0 && hp <= max)
            {
                boss.record(new Entry(name, hp, max, percent(hp, max), false), false);
                return;
            }
        }
        // Raid scaling makes a database max unreliable. A visible overhead
        // can still identify the selected individual's approximate percentage.
        int ratio = actor.getHealthRatio(), scale = actor.getHealthScale();
        if (ratio > 0 && ratio <= scale)
        {
            boss.record(new Entry(name, -1, -1, percent(ratio, scale), true), false);
        }
        else if (nativeId != id || !individual) boss.clear();
    }

    private static int formId(Actor actor)
    {
        if (!(actor instanceof NPC)) return -1;
        NPC npc = (NPC) actor;
        int id = npc.getId();
        if (id == NpcID.COWBOSS_MAPPED)
        {
            NPCComposition form = npc.getTransformedComposition();
            if (form != null) return form.getId();
        }
        return id;
    }

    private static boolean isBrutus(int id)
    {
        return id == NpcID.COWBOSS || id == NpcID.COWBOSS_ROUTEFIND || id == NpcID.COWBOSS_HARDMODE;
    }

    private static boolean dead(Actor actor)
    {
        return actor != null && (actor.isDead() || (actor.getHealthScale() > 0 && actor.getHealthRatio() == 0));
    }

    private Entry readBoss(int id, Player player, Actor actor)
    {
        if (id != ambiguousDisabledId) ambiguousDisabledId = -1;
        if (client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS) != 1)
        {
            ambiguousDisabledId = -1;
            return null;
        }
        int hp = client.getVarbitValue(VarbitID.HPBAR_HUD_HP);
        int max = client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP);
        if (max <= 0 || hp < 0) return null;

        Widget bar = client.getWidget(HpbarHud.HP);
        String name;
        if (bar != null && !bar.isHidden())
        {
            ambiguousDisabledId = -1;
            Widget title = client.getWidget(HpbarHud.CREATURE_NAME);
            name = title == null || title.isHidden() ? "" : clean(title.getText());
            if (id != lastBossId) bossActor = null;
            // Consecutive named encounters can share the -1 sentinel. Do not
            // carry the previous NPC or a held death across a title change.
            if (id == -1 && boss.last != null && !boss.last.name.equals(name.isEmpty() ? "Boss" : name))
            {
                bossActor = null;
                boss.clear();
            }
            if (actor instanceof NPC)
            {
                NPC npc = (NPC) actor;
                if (matches(npc, id) || (id == -1 && matchesTitle(npc, name))) bossActor = npc;
            }
            if (name.isEmpty() && id >= 0)
            {
                NPCComposition definition = client.getNpcDefinition(id);
                if (definition != null) name = hpName(definition, definition.getName());
            }
            if (!name.isEmpty()) nativeBar = bar;
        }
        else
        {
            if (id >= 0 && id == ambiguousDisabledId) return null;
            if (id >= 0 && id == lastBossId && hp == 0 && boss.visible() != null && boss.visible().max == max)
            {
                return new Entry(boss.visible().name, 0, max, 0, false);
            }
            // Hidden widgets can retain their previous values. Only use a disabled
            // HUD if the server still names a live boss in the player's world.
            if (id < 0 || hp == 0 || client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED) != 1)
            {
                return null;
            }
            NPC npc = uniqueLiveBoss(player.getWorldView(), id);
            if (npc == null) return null;
            bossActor = npc;
            name = hpName(npc.getTransformedComposition(), npc.getName());
        }
        return new Entry(name.isEmpty() ? "Boss" : name, hp, max, percent(hp, max), false);
    }

    private NPC uniqueLiveBoss(WorldView world, int id)
    {
        if (world == null) return null;
        NPC match = null;
        for (NPC npc : world.npcs())
        {
            if (!matches(npc, id) || dead(npc)) continue;
            if (match != null || (id == lastBossId && bossActor != null && bossActor != npc))
            {
                // An ID describes a definition, not a spawn. After one copy dies, the
                // hidden HUD can still contain its HP. Wait for a new HUD or encounter.
                ambiguousDisabledId = id;
                return null;
            }
            match = npc;
        }
        return match;
    }

    private static boolean matches(NPC npc, int id)
    {
        if (id < 0 || npc == null) return false;
        NPCComposition base = npc.getComposition();
        return formId(npc) == id || npc.getId() == id || base != null && base.getId() == id;
    }

    // Only called for an active, visible boss HUD without a definition ID.
    // An add may share the first part of a boss's name, so match the whole title.
    private static boolean matchesTitle(NPC npc, String title)
    {
        if (title.isEmpty()) return false;
        String name = clean(npc.getName());
        return title.equalsIgnoreCase(name)
            || title.equalsIgnoreCase(hpName(npc.getTransformedComposition(), name));
    }

    private Entry readTarget(Actor actor, boolean killed)
    {
        int scale = actor.getHealthScale();
        int ratio = killed ? 0 : actor.getHealthRatio();
        if (!killed && (scale <= 0 || ratio < 0 || ratio > scale)) return null;
        String name = actor.getName();
        Integer max = null;
        if (actor instanceof NPC)
        {
            NPC npc = (NPC) actor;
            NPCComposition form = npc.getTransformedComposition();
            name = hpName(form, name);
            int id = formId(npc);
            max = npcManager.getHealth(id);
            if ((max == null || max <= 0) && isBrutus(id) && form != null)
            {
                int[] stats = form.getStats();
                int hp = NPCComposition.STAT_HITPOINTS;
                if (stats != null && stats.length > hp && stats[hp] > 0) max = stats[hp];
            }
        }
        else
        {
            name = clean(name);
        }
        if (name.isEmpty()) return null;
        if (ratio == 0) return new Entry(name, 0, max == null ? -1 : max, 0, false);
        if (max == null || max <= 0)
        {
            return new Entry(name, -1, -1, percent(ratio, scale), true);
        }

        // Opponent Information uses the midpoint of the integer HP values that
        // can produce this overhead bar. Zero is reserved for an empty bar.
        long low = 1, high = max;
        if (scale > 1)
        {
            low = Math.max(1, ((long) max * (ratio - 1) + scale - 2) / (scale - 1));
            high = Math.min(max, ((long) max * ratio - 1) / (scale - 1));
        }
        if (low > high) return new Entry(name, -1, -1, percent(ratio, scale), true);
        int hp = (int) ((low + high + 1) / 2);
        return new Entry(name, hp, max, percent(hp, max), low != high);
    }

    private static String hpName(NPCComposition definition, String fallback)
    {
        String name = definition == null ? "" : clean(definition.getStringValue(ParamID.NPC_HP_NAME));
        return name.isEmpty() ? clean(fallback) : name;
    }

    private static String clean(String name)
    {
        return name == null ? "" : Text.removeTags(name).replace('\u00a0', ' ').trim();
    }

    // Match the game's boss HUD. Only an empty bar shows 0%, only a full bar shows 100%.
    private static int percent(int hp, int max)
    {
        if (hp == 0) return 0;
        return hp >= max ? 100 : Math.max(1, (int) (100L * hp / max));
    }
}
