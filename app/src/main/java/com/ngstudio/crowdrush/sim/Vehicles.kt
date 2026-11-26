package com.ngstudio.crowdrush.sim

import kotlin.math.roundToInt

/** Families of attack vehicles. Cannons are half of the fleet. */
enum class VehicleClass(val title: String, val plural: String) {
    CANNON("Cannon", "Cannons"),
    TANK("Tank", "Tanks"),
    PANZER("Panzer", "Panzers"),
    ARMY("Army Vehicle", "Army"),
    HELI("Helicopter", "Helis");
}

/**
 * One attack vehicle. [fire] is the shooting pattern used by the simulation; [style] picks the body variant
 * inside the class; [bonus] adds troop power (higher tiers hit a little harder).
 * Ids are persisted in saves (equipped + owned): never reorder, only append. Ids 0–6 are the original cannons.
 */
data class Vehicle(
    val id: Int,
    val name: String,
    val cls: VehicleClass,
    val fire: CannonType,
    val style: Int,
    val coins: Int,
    val gems: Int,
    val bonus: Float,
) {
    /** Troop strength per second relative to the starter cannon. */
    val firepower: Float get() = fire.firepower * (1f + bonus)
    val blurb: String get() = fire.blurb
}

object Vehicles {
    /** Cannon body styles. */
    const val FIELD = 0
    const val BASTION = 1
    const val ROYAL = 2
    const val IRON = 3

    private val fireMul = mapOf(
        CannonType.ROOKIE to 1f, CannonType.TWIN to 1.4f, CannonType.SPREAD to 2f, CannonType.GATLING to 2.8f,
        CannonType.PLASMA to 3.8f, CannonType.MORTAR to 4.5f, CannonType.STORM to 6f,
    )

    private fun coins(base: Int, f: CannonType) = ((base * fireMul.getValue(f)) / 500f).roundToInt() * 500
    private fun gems(base: Int, f: CannonType) = ((base * fireMul.getValue(f)) / 10f).roundToInt() * 10

    val all: List<Vehicle> = buildList {
        var id = 0
        fun add(name: String, cls: VehicleClass, fire: CannonType, style: Int, coins: Int, gems: Int, bonus: Float) {
            add(Vehicle(id++, name, cls, fire, style, coins, gems, bonus))
        }
        // ---- cannons 0–6: the original field cannons (same ids, prices and patterns as before)
        for (t in CannonType.entries) add(t.title, VehicleClass.CANNON, t, FIELD, t.coins, t.gems, 0f)
        // ---- bastion cannons (armoured ring base, no wheels)
        val bastion = listOf("Bastion" to CannonType.ROOKIE, "Twin Bastion" to CannonType.TWIN, "Fan Bastion" to CannonType.SPREAD,
            "Bastion Gatling" to CannonType.GATLING, "Siege Mortar" to CannonType.MORTAR, "Bastion Storm" to CannonType.STORM)
        for ((n, f) in bastion) add(n, VehicleClass.CANNON, f, BASTION, coins(5000, f), 0, 0.03f)
        // ---- royal cannons (gold trim, crown) — premium, paid with gems
        val royal = listOf("Royal Twins" to CannonType.TWIN, "Royal Fan" to CannonType.SPREAD, "Royal Gatling" to CannonType.GATLING,
            "Royal Plasma" to CannonType.PLASMA, "Royal Mortar" to CannonType.MORTAR, "Crown Storm" to CannonType.STORM)
        for ((n, f) in royal) add(n, VehicleClass.CANNON, f, ROYAL, 0, gems(90, f), 0.06f)
        // ---- iron cannons (riveted plates, smokestack)
        val iron = listOf("Iron Rookie" to CannonType.ROOKIE, "Iron Twin" to CannonType.TWIN, "Iron Gatling" to CannonType.GATLING,
            "Iron Plasma" to CannonType.PLASMA, "Iron Mortar" to CannonType.MORTAR, "Iron Storm" to CannonType.STORM)
        for ((n, f) in iron) add(n, VehicleClass.CANNON, f, IRON, coins(7000, f), 0, 0.05f)
        // ---- tanks (style 0 light, 1 heavy)
        val tanks = listOf(Triple("Scout Tank", CannonType.ROOKIE, 0), Triple("Bulldog", CannonType.TWIN, 0), Triple("Hornet", CannonType.SPREAD, 0),
            Triple("Shredder", CannonType.GATLING, 0), Triple("Viper", CannonType.PLASMA, 1), Triple("Thunder", CannonType.MORTAR, 1),
            Triple("Rhino", CannonType.STORM, 1), Triple("Warlord", CannonType.TWIN, 1))
        for ((n, f, st) in tanks) add(n, VehicleClass.TANK, f, st, coins(9000 + st * 3000, f), 0, 0.06f + st * 0.01f)
        // ---- panzers (sloped armour, long barrels)
        val panzers = listOf("Iron Panzer" to CannonType.ROOKIE, "Steel Panzer" to CannonType.TWIN, "Storm Panzer" to CannonType.SPREAD,
            "Ghost Panzer" to CannonType.PLASMA, "Siege Panzer" to CannonType.MORTAR, "King Panzer" to CannonType.STORM)
        for ((i, p) in panzers.withIndex()) {
            val (n, f) = p
            if (i >= 4) add(n, VehicleClass.PANZER, f, i % 2, 0, gems(120, f), 0.09f)
            else add(n, VehicleClass.PANZER, f, i % 2, coins(14000, f), 0, 0.08f)
        }
        // ---- army vehicles (0 jeep, 1 truck, 2 APC)
        val army = listOf(Triple("Jeep Gunner", CannonType.GATLING, 0), Triple("Desert Rover", CannonType.SPREAD, 0), Triple("Armored APC", CannonType.TWIN, 2),
            Triple("Rocket Truck", CannonType.STORM, 1), Triple("Missile Carrier", CannonType.MORTAR, 1), Triple("Command Truck", CannonType.PLASMA, 2))
        for ((n, f, st) in army) add(n, VehicleClass.ARMY, f, st, coins(7000, f), 0, 0.04f)
        // ---- helicopters (premium)
        val helis = listOf("Sky Scout" to CannonType.ROOKIE, "Twin Hawk" to CannonType.TWIN, "Gunship" to CannonType.GATLING,
            "Storm Chopper" to CannonType.STORM, "Plasma Wasp" to CannonType.PLASMA)
        for ((i, p) in helis.withIndex()) add(p.first, VehicleClass.HELI, p.second, i % 2, 0, gems(140, p.second), 0.1f)
    }

    fun get(id: Int): Vehicle = all[id.coerceIn(0, all.size - 1)]

    fun ofClass(c: VehicleClass) = all.filter { it.cls == c }
}
