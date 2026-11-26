package com.ngstudio.crowdrush.levels

/**
 * Hand-designed levels 1–10. Each teaches one idea. Tutorial Guard is on for all of them,
 * so every player wins their first ten levels.
 */
object StarterLevels {

    fun build(level: Int): LevelBlueprint {
        val stages = when (level) {
            1 -> listOf(stage(fortHp = 60) { mul(0f, -9f, 2.8f, 2); mul(0f, -18f, 2.8f, 2) })
            2 -> listOf(stage(fortHp = 140) {
                wall(0f, -6f, 0f, -11f)
                mul(-2.5f, -8.5f, 2.0f, 2); mul(2.5f, -8.5f, 2.0f, 3)
                mul(0f, -18f, 2.6f, 2)
            })
            3 -> listOf(stage(fortHp = 220, waves = WaveSpec(5f, 8f, 3, 0f, 0)) {
                mul(0f, -8.5f, 2.6f, 2)
                wall(0f, -15f, 0f, -20f)
                mul(-2.5f, -17.5f, 2.0f, 2); mul(2.5f, -17.5f, 2.0f, 3)
            })
            4 -> listOf(
                stage(fortHp = 200, waves = WaveSpec(5f, 7.5f, 4, 0f, 0)) {
                    hoop(HoopKind.BURST, 0f, -8.5f, 1.6f, 12)
                    mul(-3.35f, -8.5f, 1.4f, 2); mul(3.35f, -8.5f, 1.4f, 2)
                    mul(0f, -18f, 2.8f, 2)
                },
                stage(fortHp = 300, waves = WaveSpec(4.5f, 7f, 4, 0f, 0)) {
                    wall(0.7f, -6f, 0.7f, -13.2f)
                    mul(2.85f, -7.2f, 1.75f, 2); mul(2.85f, -9.7f, 1.75f, 2); mul(2.85f, -12.2f, 1.75f, 2)
                    mul(-2.2f, -9.5f, 2.3f, 3)
                    mul(0f, -19f, 2.6f, 2)
                }
            )
            5 -> listOf(StageBlueprint(
                hoops = listOf(
                    HoopSpec(HoopKind.MULTIPLY, -2.5f, -8.5f, 2.0f, 2), HoopSpec(HoopKind.MULTIPLY, 2.5f, -8.5f, 2.0f, 3),
                    HoopSpec(HoopKind.BURST, 0f, -14f, 1.6f, 12), HoopSpec(HoopKind.MULTIPLY, 0f, -19f, 3.4f, 2),
                ),
                props = funnel(0f), fort = null, boss = null, waves = null, vaultSeconds = 20f, bestLaneX = 2.5f, bestGain = 6f, avgGain = 3f,
            ))
            6 -> listOf(
                stage(fortHp = 320, waves = WaveSpec(5f, 7f, 5, 0f, 0)) {
                    wall(0f, -6f, 0f, -11f)
                    mul(-2.5f, -8.5f, 2.0f, 3); mul(2.5f, -8.5f, 2.0f, 2)
                    mul(0f, -18f, 2.6f, 2)
                },
                stage(fortHp = 420, waves = WaveSpec(4.5f, 7f, 5, 0f, 0)) {
                    wall(-1.7f, -6.3f, -1.7f, -10.5f); wall(1.7f, -6.3f, 1.7f, -10.5f)
                    mul(-3.35f, -8.5f, 1.4f, 2); mul(0f, -8.5f, 1.45f, 3); mul(3.35f, -8.5f, 1.4f, 2)
                    wall(-4.9f, -15.4f, -1.5f, -19f); wall(4.9f, -15.4f, 1.5f, -19f)
                    mul(0f, -20.2f, 1.5f, 3)
                }
            )
            7 -> listOf(
                stage(fortHp = 340, waves = WaveSpec(5f, 6.5f, 5, 0f, 0)) {
                    hoop(HoopKind.MULTIPLY, 0f, -8f, 1.6f, 3, 2.6f, 0.8f, 0f)
                    bumper(-2.5f, -15f); bumper(0f, -16.2f); bumper(2.5f, -15f)
                    mul(0f, -20.5f, 3.2f, 2)
                },
                stage(fortHp = 460, waves = WaveSpec(4.5f, 6.5f, 5, 0f, 0)) {
                    bumper(-3.5f, -7f); bumper(-2.2f, -8.5f); bumper(-0.6f, -9.4f); bumper(1.0f, -9.4f)
                    mul(3f, -11.7f, 1.8f, 3); mul(-2.5f, -12.1f, 1.8f, 2)
                    mul(-1.6f, -17.4f, 1.5f, 2); mul(1.6f, -17.4f, 1.5f, 2)
                }
            )
            8 -> listOf(
                stage(fortHp = 380, waves = WaveSpec(5f, 6.5f, 6, 0f, 0)) {
                    wall(0.4f, -6.5f, 0.4f, -12.7f)
                    hoop(HoopKind.DIVIDE, 2.7f, -7.9f, 1.9f, 2); mul(2.7f, -10.9f, 1.9f, 3)
                    mul(-2.4f, -8.7f, 2.2f, 2); mul(-2.4f, -11.9f, 2.2f, 2)
                    pipe(3.9f, -15.8f, -3.2f, -21.6f); mul(-3.2f, -22.4f, 1.35f, 3)
                    mul(0.6f, -19f, 2.2f, 2)
                },
                stage(fortHp = 520, waves = WaveSpec(4.5f, 6.5f, 6, 0f, 0)) {
                    pillar(0f, -8f, 1.2f)
                    mul(-2.8f, -10.1f, 2.0f, 3); mul(2.8f, -10.1f, 2.0f, 2)
                    hoop(HoopKind.DIVIDE, -2.5f, -17.5f, 2.2f, 2); mul(2.5f, -17.5f, 2.2f, 2)
                }
            )
            9 -> listOf(
                stage(fortHp = 320, waves = WaveSpec(5f, 6f, 6, 0f, 0)) {
                    mul(0f, -8.5f, 2.6f, 3)
                    wall(0f, -15f, 0f, -20f); mul(-2.5f, -17.5f, 2f, 2); mul(2.5f, -17.5f, 2f, 2)
                },
                stage(fortHp = 440, waves = WaveSpec(4.5f, 6f, 6, 0f, 0)) {
                    wall(-4.9f, -6f, -1.5f, -9.6f); wall(4.9f, -6f, 1.5f, -9.6f)
                    mul(0f, -10.8f, 1.5f, 3)
                    mul(-1.6f, -17.4f, 1.5f, 2); mul(1.6f, -17.4f, 1.5f, 2)
                },
                stage(fortHp = 580, waves = WaveSpec(4f, 6f, 6, 0.45f, 14)) {
                    mul(-2.5f, -8.5f, 2.2f, 3); mul(2.5f, -8.5f, 2.2f, 2)
                    bumper(-1.2f, -15.5f); bumper(1.2f, -15.5f)
                    mul(0f, -18f, 1.2f, 3)
                }
            )
            10 -> listOf(
                stage(fortHp = 380, waves = WaveSpec(5f, 6.5f, 5, 0f, 0)) {
                    wall(0f, -6f, 0f, -11f)
                    mul(-2.5f, -8.5f, 2.0f, 3); mul(2.5f, -8.5f, 2.0f, 2)
                    mul(0f, -18f, 2.8f, 2)
                },
                StageBlueprint(
                    hoops = listOf(
                        HoopSpec(HoopKind.MULTIPLY, -2.5f, -8.5f, 2.0f, 2), HoopSpec(HoopKind.MULTIPLY, 2.5f, -8.5f, 2.0f, 3),
                        HoopSpec(HoopKind.MULTIPLY, 0f, -17f, 3.0f, 2),
                    ),
                    props = listOf(PropSpec(PropKind.WALL, 0f, -6f, 0f, -11f)),
                    fort = null,
                    boss = BossSpec(style = 0, hp = 900, speed = 0.42f, stompEvery = 6.5f, summonEvery = 8f, summonCount = 4),
                    waves = null, bestLaneX = 2.5f, bestGain = 6f, avgGain = 3.5f,
                )
            )
            else -> error("Starter level out of range: $level")
        }
        val kind = DifficultyScript.kindOf(level)
        val cue = when (level) {
            1 -> TutorialCue.AIM_AND_FIRE; 2 -> TutorialCue.CHOOSE_LANE; 3 -> TutorialCue.STOP_GRUMPS
            4 -> TutorialCue.BURST_HOOP; 5 -> TutorialCue.SUGAR_RUSH; 6 -> TutorialCue.HERO
            7 -> TutorialCue.BUMPERS; 8 -> TutorialCue.RED_HOOPS; 9 -> TutorialCue.BRUTE; else -> TutorialCue.BOSS
        }
        val d = DifficultyScript.difficulty(level)
        // from level 5 on the training wheels come off: bigger, faster waves, brutes and tougher forts
        val hard = toughen(level, stages)
        return LevelBlueprint(level, kind, ThemeSchedule.theme(level), ThemeSchedule.variant(level), d, hard,
            parSeconds = DifficultyScript.parSeconds(level, hard.size, d) + 10, tutorialGuard = level <= TUTORIAL_GUARD_LAST, tutorial = cue)
    }

    /** Levels 1–4 can't be lost (tutorial guard); 5 is a bonus vault; 6–10 are real fights. */
    const val TUTORIAL_GUARD_LAST = 4

    private class Tough(val size: Float, val interval: Float, val hp: Float, val brute: Float, val bruteHp: Int, val speed: Float)

    private val TOUGH = mapOf(
        6 to Tough(8.0f, 0.8f, 1.45f, 0f, 0, 1.05f),
        7 to Tough(9.0f, 0.76f, 1.55f, 0.25f, 16, 1.08f),
        8 to Tough(9.0f, 0.72f, 1.65f, 0.3f, 18, 1.1f),
        9 to Tough(9.5f, 0.7f, 1.75f, 0.45f, 22, 1.12f),
        10 to Tough(10f, 0.7f, 1.75f, 0.35f, 20, 1.12f),
    )

    private fun toughen(level: Int, stages: List<StageBlueprint>): List<StageBlueprint> {
        val t = TOUGH[level] ?: return stages
        return stages.map { st ->
            val w = st.waves?.let { w ->
                w.copy(size = (w.size * t.size).toInt().coerceAtLeast(1), interval = w.interval * t.interval, firstDelay = w.firstDelay * 0.8f,
                    bruteChance = maxOf(w.bruteChance, t.brute), bruteHp = maxOf(w.bruteHp, t.bruteHp), spread = 2.4f, speedMul = t.speed)
            }
            val fort = st.fort?.let { it.copy(hp = (it.hp * t.hp).toInt()) }
            val boss = st.boss?.let { it.copy(hp = (it.hp * 1.9f).toInt(), summonEvery = 5.5f, summonCount = 10, stompEvery = 5.5f) }
            st.copy(waves = w, fort = fort, boss = boss)
        }
    }

    private fun funnel(fortX: Float) = listOf(
        PropSpec(PropKind.WALL, -5f, -23.2f, fortX - 2.9f, -27.2f),
        PropSpec(PropKind.WALL, 5f, -23.2f, fortX + 2.9f, -27.2f),
    )

    private inline fun stage(fortHp: Int, waves: WaveSpec? = null, block: StageBuilder.() -> Unit): StageBlueprint {
        val b = StageBuilder()
        b.block()
        val props = b.props + funnel(0f)
        val r = LaneGraph.analyze(b.hoops, props)
        return StageBlueprint(b.hoops, props, FortSpec(0f, Geo.FORT_Z, fortHp), null, waves, bestLaneX = r.bestX, bestGain = r.bestGain, avgGain = r.avgGain)
    }
}
