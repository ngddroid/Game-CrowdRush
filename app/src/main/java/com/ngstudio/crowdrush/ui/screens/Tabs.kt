package com.ngstudio.crowdrush.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ngstudio.crowdrush.ads.SimulatedAdGateway
import com.ngstudio.crowdrush.app.AppState
import com.ngstudio.crowdrush.app.LocalServices
import com.ngstudio.crowdrush.app.Popup
import com.ngstudio.crowdrush.data.Profile
import com.ngstudio.crowdrush.levels.Balance
import com.ngstudio.crowdrush.levels.Upgrade
import com.ngstudio.crowdrush.meta.Achievements
import com.ngstudio.crowdrush.meta.Economy
import com.ngstudio.crowdrush.meta.Quests
import com.ngstudio.crowdrush.sim.CannonType
import com.ngstudio.crowdrush.sim.HeroType
import com.ngstudio.crowdrush.sim.PowerUp
import com.ngstudio.crowdrush.sim.VehicleClass
import com.ngstudio.crowdrush.sim.Vehicles
import com.ngstudio.crowdrush.ui.kit.BodyText
import com.ngstudio.crowdrush.ui.kit.Btn
import com.ngstudio.crowdrush.ui.kit.CandyBar
import com.ngstudio.crowdrush.ui.kit.DarkCard
import com.ngstudio.crowdrush.ui.kit.GameButton
import com.ngstudio.crowdrush.ui.kit.GameIcon
import com.ngstudio.crowdrush.ui.kit.GameText
import com.ngstudio.crowdrush.ui.kit.Icon
import com.ngstudio.crowdrush.ui.kit.Panel
import com.ngstudio.crowdrush.ui.kit.Ribbon
import com.ngstudio.crowdrush.ui.kit.SectionHeader
import com.ngstudio.crowdrush.ui.kit.TextButton3D
import com.ngstudio.crowdrush.ui.kit.formatNum
import com.ngstudio.crowdrush.ui.kit.pressable
import com.ngstudio.crowdrush.ui.theme.GC
import com.ngstudio.crowdrush.ui.kit.horizontalEdgeFade
import com.ngstudio.crowdrush.world.Catalog
import com.ngstudio.crowdrush.world.Themes

// ================================================================= common buttons

@Composable
private fun PriceButton(coins: Int, gems: Int, p: Profile, modifier: Modifier = Modifier, onBuy: () -> Unit) {
    val affordable = Economy.canAfford(p, coins, gems)
    GameButton(modifier.height(44.dp), style = if (affordable) (if (gems > 0) Btn.PINK else Btn.GREEN) else Btn.GREY, enabled = true, corner = 14.dp, depth = 4.dp, onClick = onBuy) {
        Icon(if (gems > 0) GameIcon.GEM else GameIcon.COIN, 20.dp)
        Spacer(Modifier.width(4.dp))
        GameText(priceText((if (gems > 0) gems else coins).toLong()), 16.sp, maxLines = 1, outlineWidth = 2.dp)
    }
}

/** Compact price for narrow buttons: 9,500 · 22.5K · 150K. */
private fun priceText(v: Long): String = when {
    v >= 100_000 -> "${v / 1000}K"
    v >= 10_000 -> if (v % 1000 == 0L) "${v / 1000}K" else String.format(java.util.Locale.US, "%.1fK", v / 1000.0)
    else -> formatNum(v)
}

/** True when rewarded ads are simulated (debug builds): every locked item gets a free "watch ad" unlock. */
@Composable
private fun debugAds(): Boolean = LocalServices.current.ads is SimulatedAdGateway

/** Violet "watch ad" button that opens the simulated unlock dialog (debug builds only). */
@Composable
private fun AdButton(state: AppState, title: String, item: String, modifier: Modifier = Modifier, label: String = "FREE", grant: (Profile) -> Profile) {
    GameButton(modifier.height(40.dp), style = Btn.VIOLET, corner = 12.dp, depth = 3.dp, onClick = { state.popup = Popup.AdUnlock(title, item, grant) }) {
        Icon(GameIcon.VIDEO, 18.dp)
        Spacer(Modifier.width(4.dp))
        GameText(label, 13.sp, maxLines = 1, outlineWidth = 1.5.dp)
    }
}

private fun buy(state: AppState, coins: Int, gems: Int, apply: (Profile) -> Profile, done: String, item: String = done) {
    val svc = state.svc
    val p = svc.profile.value
    val paid = Economy.spend(p, coins, gems)
    if (paid == null) { svc.sounds.play("ui_error"); state.showToast(if (gems > 0) "Not enough gems" else "Not enough coins"); return }
    svc.profile.update { apply(paid) }
    logSpend(coins, gems, item)
    svc.sounds.play("ui_purchase"); svc.haptics.play(2)
    state.showToast(done)
}

private fun logSpend(coins: Int, gems: Int, item: String) {
    com.ngstudio.crowdrush.telemetry.Telemetry.spend("coins", coins.toLong(), item)
    com.ngstudio.crowdrush.telemetry.Telemetry.spend("gems", gems.toLong(), item)
}

@Composable
private fun Segments(items: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    // equal-width tabs that always fit (the 5th tab used to be cut off)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
            .background(Color(0xCC0A0E1C), RoundedCornerShape(16.dp)).border(1.dp, GC.Line, RoundedCornerShape(16.dp)).padding(3.dp),
    ) {
        items.forEachIndexed { i, c ->
            val sel = i == selected
            Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(12.dp))
                .background(if (sel) Brush.verticalGradient(listOf(GC.Gold, GC.GoldDeep)) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)))
                .pressable { onSelect(i) }, contentAlignment = Alignment.Center) {
                GameText(c, if (items.size > 4) 13.sp else 15.sp, maxLines = 1, outlineWidth = 2.dp, color = if (sel) Color.White else GC.Lilac)
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: Float, max: Float, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BodyText(label, 11.sp, GC.Lilac, Modifier.width(62.dp), maxLines = 1)
        CandyBar((value / max).coerceIn(0.04f, 1f), Modifier.weight(1f), fill = GC.Gold, fillDark = GC.GoldDeep, height = 10.dp)
        BodyText(text, 11.sp, Color.White, Modifier.width(40.dp).padding(start = 4.dp), maxLines = 1, align = TextAlign.End)
    }
}

// ================================================================= shop

@Composable
fun ShopTab(state: AppState, p: Profile) {
    var cat by rememberSaveable { mutableIntStateOf(0) }
    val cats = listOf("Vehicles", "Powers", "Paint", "Squads", "Trails")
    val ads = debugAds()
    Column(Modifier.fillMaxSize()) {
        Ribbon("ARMORY", Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), color = GC.GoldDeep, dark = Color(0xFF8A4A00))
        Segments(cats, cat) { cat = it }
        when (cat) {
            0 -> VehicleList(state, p, ads)
            1 -> PowerList(state, p, ads)
            else -> LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (cat) {
                    2 -> items(Catalog.blasters) { s ->
                        ShopCard(state, s.name, p.blaster == s.id, s.id in p.ownedBlasters, s.price, s.gems, p, ads, { VehiclePreview(Vehicles.get(p.cannon), s, it) },
                            onEquip = { state.svc.profile.update { it.copy(blaster = s.id) } },
                            onBuy = { buy(state, s.price, s.gems, { it.copy(ownedBlasters = it.ownedBlasters + s.id, blaster = s.id) }, "${s.name} unlocked!", "paint_${s.name}") },
                            grant = { it.copy(ownedBlasters = it.ownedBlasters + s.id, blaster = s.id) })
                    }
                    3 -> items(Catalog.jellies) { s ->
                        ShopCard(state, s.name, p.jelly == s.id, s.id in p.ownedJellies, s.price, s.gems, p, ads, { JellyPreview(s, it) },
                            onEquip = { state.svc.profile.update { it.copy(jelly = s.id) } },
                            onBuy = { buy(state, s.price, s.gems, { it.copy(ownedJellies = it.ownedJellies + s.id, jelly = s.id) }, "${s.name} unlocked!", "troop_${s.name}") },
                            grant = { it.copy(ownedJellies = it.ownedJellies + s.id, jelly = s.id) })
                    }
                    else -> items(Catalog.trails) { s ->
                        ShopCard(state, s.name, p.trail == s.id, s.id in p.ownedTrails, s.price, s.gems, p, ads, { TrailPreview(s, it) },
                            onEquip = { state.svc.profile.update { it.copy(trail = s.id) } },
                            onBuy = { buy(state, s.price, s.gems, { it.copy(ownedTrails = it.ownedTrails + s.id, trail = s.id) }, "${s.name} unlocked!", "trail_${s.name}") },
                            grant = { it.copy(ownedTrails = it.ownedTrails + s.id, trail = s.id) })
                    }
                }
                item(span = { GridItemSpan(2) }) { Spacer(Modifier.height(20.dp)) }
            }
        }
    }
}

@Composable
private fun ShopCard(state: AppState, name: String, equipped: Boolean, owned: Boolean, coins: Int, gems: Int, p: Profile, ads: Boolean,
                     preview: @Composable (Modifier) -> Unit, onEquip: () -> Unit, onBuy: () -> Unit, grant: (Profile) -> Profile) {
    DarkCard(Modifier.fillMaxWidth(), highlight = equipped) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.15f).clip(RoundedCornerShape(14.dp))
                .background(Brush.radialGradient(listOf(Color(0xFF2A3560), Color(0xFF0E1326)))), contentAlignment = Alignment.Center) {
                preview(Modifier.fillMaxSize().padding(8.dp))
                if (gems > 0 && !owned) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).background(GC.Pink, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) { GameText("RARE", 11.sp, outlineWidth = 1.5.dp) }
                if (!owned) Box(Modifier.align(Alignment.TopStart).padding(6.dp)) { Icon(GameIcon.LOCK, 20.dp) }
            }
            Spacer(Modifier.height(6.dp))
            GameText(name, 15.sp, maxLines = 1, outlineWidth = 2.dp)
            Spacer(Modifier.height(6.dp))
            when {
                equipped -> EquippedTag(Modifier.fillMaxWidth())
                owned -> TextButton3D("EQUIP", Modifier.fillMaxWidth().height(44.dp), Btn.BLUE, 16.sp, onClick = onEquip)
                else -> {
                    PriceButton(coins, gems, p, Modifier.fillMaxWidth(), onBuy)
                    if (ads) { Spacer(Modifier.height(6.dp)); AdButton(state, "Unlock $name", name, Modifier.fillMaxWidth(), grant = grant) }
                }
            }
        }
    }
}

@Composable
private fun EquippedTag(modifier: Modifier = Modifier) {
    Box(modifier.height(44.dp).background(GC.Gold.copy(alpha = 0.14f), RoundedCornerShape(14.dp)).border(1.5.dp, GC.Gold.copy(alpha = 0.6f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.CHECK, 18.dp, tint = GC.Gold); Spacer(Modifier.width(4.dp)); GameText("EQUIPPED", 15.sp, color = GC.Gold, outlineWidth = 2.dp) }
    }
}

@Composable
private fun VehicleList(state: AppState, p: Profile, ads: Boolean) {
    val svc = LocalServices.current
    val skin = Catalog.blasters[p.blaster.coerceIn(0, Catalog.blasters.size - 1)]
    val maxFp = Vehicles.all.maxOf { it.firepower }
    var filter by rememberSaveable { mutableIntStateOf(-1) }
    val list = if (filter < 0) Vehicles.all else Vehicles.ofClass(VehicleClass.entries[filter])
    Column(Modifier.fillMaxSize()) {
        // class filter chips with owned counts
        LazyRow(Modifier.horizontalEdgeFade(), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip("All ${p.ownedCannons.size}/${Vehicles.all.size}", filter < 0) { filter = -1 }
            }
            items(VehicleClass.entries) { c ->
                val n = Vehicles.ofClass(c)
                FilterChip("${c.plural} ${n.count { it.id in p.ownedCannons }}/${n.size}", filter == c.ordinal) { filter = c.ordinal }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list, key = { it.id }) { v ->
                val owned = v.id in p.ownedCannons
                val equipped = p.cannon == v.id
                DarkCard(Modifier.fillMaxWidth(), highlight = equipped) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(112.dp).clip(RoundedCornerShape(14.dp)).background(Brush.radialGradient(listOf(Color(0xFF2A3560), Color(0xFF0E1326)))), contentAlignment = Alignment.Center) {
                            VehiclePreview(v, skin, Modifier.fillMaxSize().padding(6.dp))
                            if (!owned) Box(Modifier.align(Alignment.TopStart).padding(5.dp)) { Icon(GameIcon.LOCK, 18.dp) }
                            Box(Modifier.align(Alignment.BottomCenter).padding(4.dp).background(classColor(v.cls).copy(alpha = 0.9f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp)) {
                                GameText(v.cls.title.uppercase(), 9.sp, outlineWidth = 1.dp, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            GameText(v.name, 17.sp, align = TextAlign.Start, maxLines = 1, outlineWidth = 2.dp, color = if (equipped) GC.Gold else Color.White)
                            BodyText(v.blurb + if (v.bonus > 0f) " · +${(v.bonus * 100).toInt()}% power" else "", 11.sp, GC.Lilac, maxLines = 2)
                            Spacer(Modifier.height(3.dp))
                            StatLine("Firepower", v.firepower, maxFp, "×" + String.format(java.util.Locale.US, "%.1f", v.firepower))
                            StatLine("Troops/s", v.fire.rateMul * v.fire.shots, 2.4f, String.format(java.util.Locale.US, "%.1f×", v.fire.rateMul * v.fire.shots))
                            Spacer(Modifier.height(5.dp))
                            when {
                                equipped -> EquippedTag(Modifier.fillMaxWidth())
                                owned -> TextButton3D("EQUIP", Modifier.fillMaxWidth().height(42.dp), Btn.BLUE, 16.sp) { svc.profile.update { Economy.equipVehicle(it, v) } }
                                else -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PriceButton(v.coins, v.gems, p, Modifier.weight(1f)) {
                                        val next = Economy.buyVehicle(svc.profile.value, v)
                                        if (next == null) { svc.sounds.play("ui_error"); state.showToast(if (v.gems > 0) "Not enough gems" else "Not enough coins") }
                                        else { svc.profile.update { next }; logSpend(v.coins, v.gems, "vehicle_${v.name}"); svc.sounds.play("unlock"); svc.haptics.play(2); state.showToast("${v.name} joins your army!") }
                                    }
                                    if (ads) AdButton(state, "Unlock ${v.name}", v.name, Modifier.weight(0.8f)) { it.copy(ownedCannons = it.ownedCannons + v.id, cannon = v.id) }
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

private fun classColor(c: VehicleClass) = when (c) {
    VehicleClass.CANNON -> Color(0xFFE08A00); VehicleClass.TANK -> Color(0xFF3B8A3E); VehicleClass.PANZER -> Color(0xFF5A6478)
    VehicleClass.ARMY -> Color(0xFF8A6A2A); VehicleClass.HELI -> Color(0xFF1E6FE0)
}

@Composable
private fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(Modifier.height(34.dp).clip(RoundedCornerShape(12.dp))
        .background(if (selected) Brush.verticalGradient(listOf(GC.Gold, GC.GoldDeep)) else Brush.verticalGradient(listOf(Color(0xFF1D2541), Color(0xFF111629))))
        .border(1.dp, if (selected) GC.Gold else GC.Line, RoundedCornerShape(12.dp))
        .pressable { onClick() }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        GameText(text, 13.sp, maxLines = 1, outlineWidth = 1.5.dp, color = if (selected) Color.White else GC.Lilac)
    }
}

@Composable
private fun PowerList(state: AppState, p: Profile, ads: Boolean) {
    val svc = LocalServices.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { BodyText("Tap a power during battle (from level ${PowerUp.UNLOCK_LEVEL}). Each one has a short cooldown.", 13.sp, GC.Lilac, align = TextAlign.Center, modifier = Modifier.fillMaxWidth()) }
        items(PowerUp.entries) { u ->
            val stock = p.powerStock.getOrElse(u.ordinal) { 0 }
            DarkCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).background(Brush.radialGradient(listOf(Color(0xFF2A3560), Color(0xFF0E1326))), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        PowerIcon(u, Modifier.size(50.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        GameText(u.title, 18.sp, align = TextAlign.Start, maxLines = 1, outlineWidth = 2.dp)
                        BodyText(u.blurb, 12.sp, GC.Lilac, maxLines = 2)
                        Row(verticalAlignment = Alignment.CenterVertically) { BodyText("Owned ", 13.sp, GC.Lilac); GameText("×$stock", 16.sp, color = GC.Gold, outlineWidth = 2.dp, maxLines = 1) }
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.width(100.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PriceButton(u.price, 0, p, Modifier.fillMaxWidth()) {
                            val next = Economy.buyPower(svc.profile.value, u)
                            if (next == null) { svc.sounds.play("ui_error"); state.showToast(if (stock >= Economy.POWER_STOCK_MAX) "Stock is full" else "Not enough coins") }
                            else { svc.profile.update { next }; logSpend(u.price, 0, "power_${u.name.lowercase()}"); svc.sounds.play("ui_purchase"); svc.haptics.play(2) }
                        }
                        if (ads) AdButton(state, "Get 3 × ${u.title}", u.title, Modifier.fillMaxWidth(), label = "+3") { pr ->
                            val s = pr.powerStock.copyOf(PowerUp.entries.size); s[u.ordinal] = minOf(Economy.POWER_STOCK_MAX, s[u.ordinal] + 3); pr.copy(powerStock = s)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

// ================================================================= workshop (upgrades + heroes)

/** Summary of what the player takes into battle: equipped vehicle, hero and the combat numbers the upgrades change. */
@Composable
private fun LoadoutCard(state: AppState, p: Profile) {
    val v = Vehicles.get(p.cannon)
    val skin = Catalog.blasters[p.blaster.coerceIn(0, Catalog.blasters.size - 1)]
    val lo = Economy.loadout(p)
    Panel(Modifier.fillMaxWidth(), corner = 20.dp, border = GC.Gold) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(104.dp).clip(RoundedCornerShape(16.dp)).background(Brush.radialGradient(listOf(Color(0xFF2E3A66), Color(0xFF0E1326))))
                .pressable { state.tab = com.ngstudio.crowdrush.app.Tab.SHOP }, contentAlignment = Alignment.Center) {
                VehiclePreview(v, skin, Modifier.fillMaxSize().padding(6.dp))
                Box(Modifier.align(Alignment.BottomCenter).padding(4.dp).background(classColor(v.cls).copy(alpha = 0.9f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp)) {
                    GameText(v.cls.title.uppercase(), 9.sp, outlineWidth = 1.dp, maxLines = 1)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                GameText(v.name, 18.sp, align = TextAlign.Start, maxLines = 1, color = GC.Gold, outlineWidth = 2.dp)
                BodyText("Hero: ${lo.hero.title} · Lv ${lo.heroLevel}", 12.sp, GC.Lilac, maxLines = 1)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniStat(GameIcon.BOLT, String.format(java.util.Locale.US, "%.1f/s", lo.fireRate * v.fire.rateMul * v.fire.shots), Modifier.weight(1f))
                    MiniStat(GameIcon.SWORDS, String.format(java.util.Locale.US, "×%.2f", lo.jellyPower), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniStat(GameIcon.SHIELD, "${lo.shield}", Modifier.weight(1f))
                    MiniStat(GameIcon.PLUS, "${lo.startSquad} start", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MiniStat(icon: GameIcon, text: String, modifier: Modifier) {
    Row(modifier.background(Color(0xCC0A0E1C), RoundedCornerShape(10.dp)).border(1.dp, GC.Line, RoundedCornerShape(10.dp)).padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, 16.dp)
        Spacer(Modifier.width(4.dp))
        GameText(text, 12.sp, maxLines = 1, outlineWidth = 1.5.dp)
    }
}

private fun upgradeIcon(u: Upgrade) = when (u) {
    Upgrade.FIRE_RATE -> GameIcon.BOLT; Upgrade.JELLY_POWER -> GameIcon.SWORDS; Upgrade.START_SQUAD -> GameIcon.PLUS
    Upgrade.HERO_CHARGE -> GameIcon.STAR; Upgrade.SHIELD -> GameIcon.SHIELD; Upgrade.COIN_BONUS -> GameIcon.COIN
}

private fun effect(u: Upgrade, lv: Int): String = when (u) {
    Upgrade.FIRE_RATE -> String.format(java.util.Locale.US, "%.1f/s", Balance.fireRate(lv))
    Upgrade.JELLY_POWER -> String.format(java.util.Locale.US, "×%.2f", Balance.jellyPower(lv))
    Upgrade.START_SQUAD -> "${Balance.startSquad(lv)}"
    Upgrade.HERO_CHARGE -> "${Balance.heroCharge(lv).toInt()} shots"
    Upgrade.SHIELD -> "${Balance.shield(lv)}"
    Upgrade.COIN_BONUS -> "+${((Balance.coinBonus(lv) - 1f) * 100).toInt()}%"
}

@Composable
fun WorkshopTab(state: AppState, p: Profile) {
    val svc = LocalServices.current
    val ads = debugAds()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Ribbon("WORKSHOP", color = GC.Blue, dark = Color(0xFF0B347A)) } }
        item { LoadoutCard(state, p) }
        item { SectionHeader("UPGRADES") }
        items(Upgrade.entries) { u ->
            val lv = p.upgrade(u)
            val cost = Economy.upgradeCost(p, u)
            DarkCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).background(Brush.verticalGradient(listOf(Color(0xFF2E3A66), Color(0xFF161C33))), RoundedCornerShape(16.dp)).border(1.5.dp, GC.LineHi, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { Icon(upgradeIcon(u), 36.dp) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        GameText(u.title, 17.sp, outlineWidth = 2.dp, align = TextAlign.Start, maxLines = 1)
                        BodyText(if (cost != null) "${effect(u, lv)} → ${effect(u, lv + 1)}" else "${effect(u, lv)} · MAX", 13.sp, GC.Lilac)
                        Spacer(Modifier.height(4.dp))
                        CandyBar(lv / u.maxLevel.toFloat(), Modifier.fillMaxWidth(), fill = GC.Sky, fillDark = GC.Blue, height = 14.dp, label = "Lv $lv")
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (cost != null) {
                            PriceButton(cost, 0, p, Modifier.fillMaxWidth()) {
                                val next = Economy.buyUpgrade(svc.profile.value, u)
                                if (next == null) { svc.sounds.play("ui_error"); state.showToast("Not enough coins") } else { svc.profile.update { next }; logSpend(cost, 0, "upgrade_${u.name.lowercase()}"); svc.sounds.play("ui_purchase"); svc.haptics.play(2) }
                            }
                            if (ads) AdButton(state, "Free ${u.title} level", u.title, Modifier.fillMaxWidth(), label = "+1 LV") { pr ->
                                if (pr.upgrade(u) >= u.maxLevel) pr else { val up = pr.upgrades.copyOf(); up[u.ordinal]++; pr.copy(upgrades = up) }
                            }
                        } else GameText("MAX", 20.sp, color = GC.Gold, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        item { SectionHeader("HEROES") }
        items(HeroType.entries) { h ->
            val t = h.ordinal
            val lv = p.heroLevels.getOrElse(t) { -1 }
            val levelGate = Economy.heroUnlockLevel[t]
            DarkCard(Modifier.fillMaxWidth(), highlight = p.hero == t && lv >= 0, accent = heroColors[t]) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(80.dp).background(Brush.radialGradient(listOf(Color(0xFF2A3560), Color(0xFF0E1326))), RoundedCornerShape(16.dp))) {
                        HeroPreview(t, Modifier.fillMaxSize(), locked = lv < 0)
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        GameText(h.title, 18.sp, color = heroColors[t], outlineWidth = 2.5.dp, align = TextAlign.Start, maxLines = 1)
                        BodyText(h.role, 13.sp, GC.Lilac)
                        if (lv >= 0) CandyBar(lv / Economy.HERO_MAX.toFloat(), Modifier.fillMaxWidth().padding(top = 4.dp), fill = GC.Gold, fillDark = GC.GoldDeep, height = 14.dp, label = "Lv $lv")
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.width(104.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val unlockGrant: (Profile) -> Profile = { pr -> val hl = pr.heroLevels.copyOf(HeroType.entries.size); if (hl[t] < 0) hl[t] = 0; pr.copy(heroLevels = hl, hero = t) }
                        when {
                            lv < 0 && p.maxUnlocked < levelGate -> {
                                Box(Modifier.fillMaxWidth().height(40.dp).background(Color(0x55000000), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.LOCK, 18.dp); Spacer(Modifier.width(4.dp)); GameText("Lv $levelGate", 14.sp, outlineWidth = 2.dp) }
                                }
                                if (ads) AdButton(state, "Recruit ${h.title}", h.title, Modifier.fillMaxWidth(), grant = unlockGrant)
                            }
                            lv < 0 -> {
                                PriceButton(0, Economy.heroUnlockGems[t], p, Modifier.fillMaxWidth()) {
                                    val next = Economy.unlockHero(svc.profile.value, t)
                                    if (next == null) { svc.sounds.play("ui_error"); state.showToast("Not enough gems") } else { svc.profile.update { next }; svc.sounds.play("unlock"); state.showToast("${h.title} joined your army!") }
                                }
                                if (ads) AdButton(state, "Recruit ${h.title}", h.title, Modifier.fillMaxWidth(), grant = unlockGrant)
                            }
                            else -> {
                                if (p.hero != t) TextButton3D("EQUIP", Modifier.fillMaxWidth().height(40.dp), Btn.BLUE, 15.sp) { svc.profile.update { it.copy(hero = t) } }
                                if (lv < Economy.HERO_MAX) {
                                    PriceButton(Economy.heroUpgradeCost(lv), 0, p, Modifier.fillMaxWidth()) {
                                        val next = Economy.upgradeHero(svc.profile.value, t)
                                        if (next == null) { svc.sounds.play("ui_error"); state.showToast("Not enough coins") } else { svc.profile.update { next }; svc.sounds.play("ui_purchase") }
                                    }
                                    if (ads) AdButton(state, "Free ${h.title} level", h.title, Modifier.fillMaxWidth(), label = "+1 LV") { pr ->
                                        val hl = pr.heroLevels.copyOf(HeroType.entries.size); if (hl[t] in 0 until Economy.HERO_MAX) hl[t]++; pr.copy(heroLevels = hl)
                                    }
                                } else GameText("MAX", 18.sp, color = GC.Gold)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

// ================================================================= worlds / themes

@Composable
fun ThemesTab(state: AppState, p: Profile) {
    val svc = LocalServices.current
    val ads = debugAds()
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(2) }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Ribbon("BATTLEFIELDS", color = GC.Green, dark = Color(0xFF0B5F28))
                BodyText("Pick the look of every battle — or follow your current world.", 14.sp, GC.Lilac, align = TextAlign.Center)
            }
        }
        item(span = { GridItemSpan(2) }) {
            val sel = p.theme < 0
            DarkCard(Modifier.fillMaxWidth(), highlight = sel) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(GameIcon.MAP, 48.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        GameText("Auto · Follow World", 17.sp, outlineWidth = 2.dp, align = TextAlign.Start)
                        BodyText("A new battlefield every 50 levels", 13.sp, GC.Lilac)
                    }
                    if (sel) GameText("ON", 18.sp, color = GC.Gold) else TextButton3D("USE", Modifier.height(44.dp), Btn.BLUE, 16.sp) { svc.profile.update { it.copy(theme = -1) } }
                }
            }
        }
        items(Themes.all) { t ->
            val owned = t.id in p.ownedThemes || Economy.themeUnlockable(p, t.id)
            val sel = p.theme == t.id
            DarkCard(Modifier.fillMaxWidth(), highlight = sel) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1.2f).clip(RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        ThemePreview(t, Modifier.fillMaxSize())
                        if (!owned) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) { Icon(GameIcon.LOCK, 40.dp); Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.STAR, 18.dp); GameText(" ${p.totalStars}/${t.starCost}", 14.sp, outlineWidth = 2.dp) } }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    GameText(t.name, 15.sp, outlineWidth = 2.dp, maxLines = 1)
                    Spacer(Modifier.height(6.dp))
                    when {
                        sel -> EquippedTag(Modifier.fillMaxWidth())
                        owned -> TextButton3D("USE", Modifier.fillMaxWidth().height(42.dp), Btn.BLUE, 15.sp) {
                            svc.profile.update { it.copy(theme = t.id, ownedThemes = it.ownedThemes + t.id) }
                        }
                        else -> {
                            PriceButton(t.coinCost, 0, p, Modifier.fillMaxWidth()) {
                                buy(state, t.coinCost, 0, { it.copy(ownedThemes = it.ownedThemes + t.id, theme = t.id) }, "${t.name} unlocked!", "theme_${t.name}")
                            }
                            if (ads) { Spacer(Modifier.height(6.dp)); AdButton(state, "Unlock ${t.name}", t.name, Modifier.fillMaxWidth()) { it.copy(ownedThemes = it.ownedThemes + t.id, theme = t.id) } }
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(2) }) { Spacer(Modifier.height(20.dp)) }
    }
}

// ================================================================= quests (daily, spin, chest, quests, achievements)

@Composable
fun QuestsTab(state: AppState, p: Profile) {
    val svc = LocalServices.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Ribbon("MISSIONS", color = GC.GoldDeep, dark = Color(0xFF8A4A00)) } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureTile(GameIcon.CALENDAR, "Daily Gift", if (Economy.dailyAvailable(p)) "Ready!" else "Tomorrow", Economy.dailyAvailable(p), Modifier.weight(1f)) { state.popup = Popup.Daily }
                FeatureTile(GameIcon.WHEEL, "Lucky Spin", if (Economy.freeSpinAvailable(p)) "Free spin!" else "Come back soon", Economy.freeSpinAvailable(p), Modifier.weight(1f)) { state.popup = Popup.Spin }
                FeatureTile(GameIcon.CHEST, "Star Chest", "${p.totalStars}/${Economy.nextChestAt(p)}", Economy.chestReady(p), Modifier.weight(1f)) { state.popup = Popup.Chest }
            }
        }
        item { SectionHeader("TODAY'S MISSIONS") }
        items(p.quests.indices.toList()) { i ->
            val q = p.quests[i]
            val (c, g) = Quests.rewardOf(p, q)
            DarkCard(Modifier.fillMaxWidth(), highlight = q.progress >= q.target && !q.claimed) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(GameIcon.SCROLL, 44.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        BodyText(Quests.title(q), 15.sp, Color.White)
                        Spacer(Modifier.height(4.dp))
                        CandyBar(q.progress / q.target.toFloat(), Modifier.fillMaxWidth(), height = 16.dp, label = "${formatNum(q.progress.toLong())}/${formatNum(q.target.toLong())}")
                    }
                    Spacer(Modifier.width(10.dp))
                    when {
                        q.claimed -> Icon(GameIcon.CHECK, 34.dp, tint = GC.Lime)
                        q.progress >= q.target -> TextButton3D("CLAIM", Modifier.height(46.dp), Btn.GOLD, 15.sp, shine = true) {
                            Quests.claim(svc.profile.value, i)?.let { next -> svc.profile.update { next }; svc.sounds.play("reward_claim"); svc.haptics.play(2); state.showToast("+${if (c > 0) "$c coins" else ""}${if (g > 0) " +$g gems" else ""}") }
                        }
                        else -> Column(horizontalAlignment = Alignment.End) {
                            if (c > 0) Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.COIN, 18.dp); GameText(" $c", 14.sp, outlineWidth = 2.dp) }
                            if (g > 0) Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.GEM, 18.dp); GameText(" $g", 14.sp, outlineWidth = 2.dp) }
                        }
                    }
                }
            }
        }
        item { SectionHeader("ACHIEVEMENTS") }
        items(Achievements.items(p)) { a ->
            DarkCard(Modifier.fillMaxWidth(), highlight = a.ready) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(GameIcon.TROPHY, 44.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        GameText("${a.def.title} ${roman(a.tier + 1)}", 16.sp, outlineWidth = 2.dp, align = TextAlign.Start, maxLines = 1)
                        CandyBar((a.value.toFloat() / a.target).coerceIn(0f, 1f), Modifier.fillMaxWidth().padding(top = 4.dp), fill = GC.Gold, fillDark = GC.GoldDeep, height = 16.dp,
                            label = "${formatNum(minOf(a.value, a.target))}/${formatNum(a.target)}")
                    }
                    Spacer(Modifier.width(10.dp))
                    if (a.ready) TextButton3D("+${a.gems}", Modifier.height(46.dp), Btn.PINK, 15.sp, icon = GameIcon.GEM, shine = true) {
                        Achievements.claim(svc.profile.value, a)?.let { next -> svc.profile.update { next }; svc.sounds.play("gem_collect"); svc.haptics.play(2) }
                    } else if (a.claimed) Icon(GameIcon.CHECK, 34.dp, tint = GC.Lime)
                    else Row(verticalAlignment = Alignment.CenterVertically) { Icon(GameIcon.GEM, 18.dp); GameText(" ${a.gems}", 14.sp, outlineWidth = 2.dp) }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

private fun roman(n: Int) = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X").getOrElse(n - 1) { "$n" }

@Composable
private fun FeatureTile(icon: GameIcon, title: String, sub: String, ready: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Panel(modifier.height(132.dp).pressable(onClick = onClick), corner = 20.dp, top = if (ready) Color(0xFF2E2A14) else Color(0xFF1C2442), border = if (ready) GC.Gold else GC.LineHi) {
        Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, 48.dp)
            GameText(title, 14.sp, maxLines = 1, outlineWidth = 2.dp)
            BodyText(sub, 12.sp, if (ready) GC.Gold else GC.Lilac, align = TextAlign.Center, maxLines = 1)
        }
    }
}
