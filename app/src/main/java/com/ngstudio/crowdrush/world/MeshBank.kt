package com.ngstudio.crowdrush.world

import com.ngstudio.crowdrush.engine.GpuMesh
import com.ngstudio.crowdrush.engine.InstanceBatch
import com.ngstudio.crowdrush.engine.MeshData
import com.ngstudio.crowdrush.engine.RenderKit
import com.ngstudio.crowdrush.sim.CannonType

/**
 * All shared actor meshes, uploaded once. Skin-dependent meshes (blaster body, jelly hats) are cached on demand.
 * Must be used on the GL thread.
 */
class MeshBank(val kit: RenderKit) {
    private val cache = HashMap<String, GpuMesh>()
    private val batches = HashMap<String, InstanceBatch>()

    fun mesh(key: String, build: () -> MeshData): GpuMesh = cache.getOrPut(key) { GpuMesh(build()) }

    /** A lit instance batch bound to a mesh, reused every frame. */
    fun batch(key: String, cap: Int = 32, build: () -> MeshData): InstanceBatch =
        batches.getOrPut(key) { kit.newLit(mesh(key, build), cap) }

    /** Player troops (hi detail near the camera, lo for the far crowd). */
    fun jellyHi(hat: Int) = batch("troop_hi_$hat", 256) { Figures.troop(true, hat) }
    fun jellyLo(hat: Int) = batch("troop_lo_$hat", 512) { Figures.troop(false, hat) }
    val grump get() = batch("grunt", 256) { Figures.grunt(false) }
    val grumpLo get() = batch("grunt_lo", 256) { Figures.grunt(false, hi = false) }
    val grumpMini get() = batch("grunt_mini", 512) { Figures.mini(true) }
    val troopMini get() = batch("troop_mini", 1024) { Figures.mini(false) }
    val grumpArmor get() = batch("grunt_armor", 128) { Figures.grunt(true) }
    val brute get() = batch("brute", 8) { Figures.brute() }
    fun hero(t: Int) = batch("hero_$t", 8) { Figures.hero(t) }
    fun blasterBody(skin: BlasterSkin, type: CannonType) = vehicleBody(skin, com.ngstudio.crowdrush.sim.Vehicles.get(type.ordinal))
    fun vehicleBody(skin: BlasterSkin, v: com.ngstudio.crowdrush.sim.Vehicle) = batch("veh_${skin.id}_${v.id}", 2) { Cannons.buildVehicle(skin, v) }
    val rotor get() = batch("rotor", 2) { Cannons.rotor() }
    fun blasterDome(tall: Boolean) = batch("dome_$tall", 2) { Models.blasterDome(tall) }
    val wheel get() = batch("wheel", 8) { Models.wheel() }
    val shieldBubble get() = batch("shield", 2) { Models.blasterDome(false) }
    val fortKeep get() = batch("fort_keep2", 8) { Models.fortKeep() }
    val fortTower get() = batch("fort_tower2", 16) { Models.fortTower() }
    val fortGate get() = batch("fort_gate", 8) { Models.fortGate() }
    val flag get() = batch("flag", 8) { Models.flag() }
    val rubble get() = batch("rubble", 8) { Models.rubble() }
    val debris get() = batch("debris", 64) { Models.debrisBlock() }
    val vaultBase get() = batch("vault_base", 2) { Models.vaultBase() }
    val vaultGlass get() = batch("vault_glass", 2) { Models.vaultGlass() }
    val hoopPost get() = batch("gate_post", 48) { Models.hoopPost() }
    val hoopBeam get() = batch("gate_beam", 24) { Models.hoopBeam() }
    val hoopPanel get() = batch("hoop_panel", 24) { Models.hoopPanel() }
    val bumper get() = batch("bumper", 16) { Models.bumper() }
    val fanBase get() = batch("fan_base", 8) { Models.fanBase() }
    val fanRotor get() = batch("fan_rotor", 8) { Models.fanRotor() }
    val sweeperHub get() = batch("sweeper_hub", 8) { Models.sweeperHub() }
    val sweeperBar get() = batch("sweeper_bar", 8) { Models.sweeperBar() }
    val saw get() = batch("saw", 8) { Models.sawBlade() }
    val crate get() = batch("crate", 16) { Models.crate() }
    val turret get() = batch("turret", 8) { Models.turret() }
    val ball get() = batch("ball", 8) { Models.ball() }
    fun bossBody(style: Int) = batch("boss_body_$style", 2) { Models.bossBody(style) }
    fun bossArm(style: Int) = batch("boss_arm_$style", 4) { Models.bossArm(style) }

    // ---- rival faction meshes (resolve once per level; keys allocate strings)
    fun grump(fa: Faction) = batch("grunt_${fa.id}", 256) { Figures.grunt(fa, false) }
    fun grumpLo(fa: Faction) = batch("grunt_lo_${fa.id}", 256) { Figures.grunt(fa, false, hi = false) }
    fun grumpMini(fa: Faction) = batch("grunt_mini_${fa.id}", 512) { Figures.mini(true, fa) }
    fun grumpArmor(fa: Faction) = batch("grunt_armor_${fa.id}", 128) { Figures.grunt(fa, true) }
    fun brute(fa: Faction) = batch("brute_${fa.id}", 8) { Figures.brute(fa) }
    fun warlord(fa: Faction) = batch("warlord_${fa.id}", 2) { Figures.warlord(fa) }
    fun fortKeep(fa: Faction) = batch("fort_keep_${fa.id}", 8) { Models.fortKeep(fa) }
    fun fortTower(fa: Faction) = batch("fort_tower_${fa.id}", 16) { Models.fortTower(fa) }
    fun fortGate(fa: Faction) = batch("fort_gate_${fa.id}", 8) { Models.fortGate(fa) }
    fun flag(fa: Faction) = batch("flag_${fa.id}", 8) { Models.flag(fa) }
    fun rubble(fa: Faction) = batch("rubble_${fa.id}", 8) { Models.rubble(fa) }

    fun clearAll() { for (b in batches.values) b.clear() }
}
