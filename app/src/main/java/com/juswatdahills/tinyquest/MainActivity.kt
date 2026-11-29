package com.juswatdahills.tinyquest

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        setContentView(GameView(this))
    }
}

private class GameView(context: Context) : View(context) {
    private val paint = Paint().apply { isAntiAlias = false; isFilterBitmap = false }
    private val worldWidth = 7200f
    private val ground get() = height * .79f
    private var px = 150f
    private var py = 0f
    private var vy = 0f
    private var camera = 0f
    private var facing = 1f
    private var hp = 100
    private var maxHp = 100
    private var mana = 100f
    private var coins = 0
    private var score = 0
    private var stage = 0
    private var inMenu = true
    private var selectedHero = 0
    private var worldReady = false
    private var message = "RUN • JUMP • FIGHT"
    private var messageTimer = 2.5f
    private var gameOver = false
    private var won = false
    private var grounded = false
    private var joy = 0f
    private var lastFrame = 0L
    private var attackCooldown = 0f
    private var skillCooldown = 0f
    private var hurtCooldown = 0f
    private var attackFlash = 0f
    private var animTime = 0f
    private val enemies = mutableListOf<Enemy>()
    private val shots = mutableListOf<Shot>()
    private val enemyShots = mutableListOf<Shot>()
    private val platforms = mutableListOf<Platform>()
    private val pickups = mutableListOf<Pickup>()
    private data class Enemy(var x: Float, var y: Float, var hp: Int, var kind: Int, var alive: Boolean = true, var dir: Float = -1f, var cooldown: Float = 0f, val weapon: Int = 0, val maxHp: Int = hp, val speed: Float = 65f, val damage: Int = 9)
    private data class Shot(var x: Float, var y: Float, var dir: Float, var life: Float = 2f, var hostile: Boolean = false)
    private data class Platform(val x: Float, val y: Float, val w: Float)
    private data class Pickup(var x: Float, var y: Float, var kind: Int, var taken: Boolean = false)

    init { isFocusable = true }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && !worldReady) {
            worldReady = true
            // Enemies and platforms must be placed after Android reports the real view height.
            reset()
            inMenu = true
        }
    }

    private fun reset() {
        px = 150f; py = ground - 44f; vy = 0f; camera = 0f
        lastFrame = 0L
        maxHp = when (selectedHero) { 0 -> 140; 1 -> 85; else -> 110 }
        hp = maxHp; mana = 100f; coins = 0; score = 0; stage = 0
        gameOver = false; won = false; joy = 0f
        enemies.clear(); shots.clear(); enemyShots.clear(); platforms.clear(); pickups.clear()
        val platformData = listOf(
            Triple(420f, .58f, 150f), Triple(720f, .49f, 130f), Triple(1040f, .60f, 170f),
            Triple(1480f, .55f, 160f), Triple(1810f, .46f, 150f), Triple(2220f, .60f, 180f),
            Triple(2670f, .54f, 170f), Triple(3020f, .45f, 150f), Triple(3440f, .58f, 180f),
            Triple(3820f, .50f, 160f), Triple(4210f, .60f, 180f), Triple(4580f, .52f, 170f),
            Triple(4920f, .45f, 150f), Triple(5260f, .58f, 190f), Triple(5600f, .48f, 160f),
            Triple(5940f, .55f, 190f), Triple(6280f, .44f, 170f), Triple(6620f, .58f, 180f)
        )
        platformData.forEach { platforms.add(Platform(it.first, height * it.second, it.third)) }
        // Six increasingly dangerous regions. Enemy Y is based on the measured ground.
        val enemyPlan = listOf(
            Triple(520f, 0, 0), Triple(820f, 0, 0), Triple(1120f, 1, 1),
            Triple(1510f, 0, 0), Triple(1780f, 1, 1), Triple(2150f, 0, 0),
            Triple(2490f, 1, 1), Triple(2810f, 2, 2), Triple(3160f, 1, 1),
            Triple(3480f, 2, 2), Triple(3810f, 1, 1), Triple(4140f, 2, 2),
            Triple(4480f, 1, 1), Triple(4820f, 2, 2), Triple(5150f, 2, 2),
            Triple(5480f, 1, 1), Triple(5790f, 2, 2), Triple(6120f, 2, 2),
            Triple(6500f, 2, 2), Triple(6900f, 3, 3)
        )
        enemyPlan.forEachIndexed { i, item ->
            val kind = item.second
            val baseHp = when (kind) { 0 -> 4; 1 -> 9; 2 -> 16; else -> 95 }
            val weapon = when (kind) { 0 -> 0; 1 -> 1; 2 -> 2; else -> 3 }
            val speed = when (kind) { 0 -> 78f; 1 -> 52f; 2 -> 38f; else -> 24f }
            val damage = when (kind) { 0 -> 6; 1 -> 10; 2 -> 15; else -> 22 }
            enemies.add(Enemy(item.first, ground - if (kind == 3) 76f else 34f, baseHp, kind,
                weapon = weapon, maxHp = baseHp, speed = speed, damage = damage))
        }
        for (x in listOf(350f, 650f, 970f, 1380f, 1740f, 2140f, 2580f, 2940f, 3370f, 3750f, 4150f, 4520f, 4860f, 5200f, 5550f, 5900f, 6250f, 6600f)) {
            pickups.add(Pickup(x, ground - 65f, 0))
        }
        pickups.add(Pickup(1120f, ground - 150f, 1))
        pickups.add(Pickup(3140f, ground - 145f, 1))
        say("THE GREEN WILDS • STAGE 1")
    }

    private fun say(text: String) { message = text; messageTimer = 2.2f }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.currentTimeMillis()
        val dt = if (lastFrame == 0L) .016f else ((now - lastFrame).coerceIn(1L, 34L) / 1000f)
        lastFrame = now
        if (py == 0f) py = ground - 44f
        if (!inMenu && !gameOver && !won) update(dt)
        drawScene(canvas)
        postInvalidateDelayed(16)
    }

    private fun update(dt: Float) {
        animTime += dt
        attackCooldown = (attackCooldown - dt).coerceAtLeast(0f)
        skillCooldown = (skillCooldown - dt).coerceAtLeast(0f)
        hurtCooldown = (hurtCooldown - dt).coerceAtLeast(0f)
        attackFlash = (attackFlash - dt).coerceAtLeast(0f)
        messageTimer = (messageTimer - dt).coerceAtLeast(0f)
        mana = (mana + 9f * dt).coerceAtMost(100f)

        val oldBottom = py + 44f
        val moveSpeed = when (selectedHero) { 0 -> 275f; 1 -> 315f; else -> 350f }
        px = (px + joy * moveSpeed * dt).coerceIn(20f, worldWidth - 35f)
        if (joy != 0f) facing = if (joy > 0f) 1f else -1f
        vy += 1500f * dt
        py += vy * dt
        grounded = false
        if (py + 44f >= ground) { py = ground - 44f; vy = 0f; grounded = true }
        if (vy >= 0f) {
            platforms.forEach { platform ->
                if (px + 13f > platform.x && px - 13f < platform.x + platform.w &&
                    oldBottom <= platform.y + 5f && py + 44f >= platform.y) {
                    py = platform.y - 44f; vy = 0f; grounded = true
                }
            }
        }
        if (py > height + 120f) hurt(30)
        camera = (px - width * .36f).coerceIn(0f, worldWidth - width.toFloat())

        enemies.filter { it.alive }.forEach { e ->
            e.cooldown = (e.cooldown - dt).coerceAtLeast(0f)
            val distance = px - e.x
            if (abs(distance) < (if (e.kind == 3) 650f else 390f)) {
                e.dir = if (distance < 0f) -1f else 1f
                e.x += e.dir * e.speed * dt
                if (e.weapon > 0 && e.cooldown <= 0f && abs(distance) < (if (e.kind == 3) 650f else 390f)) {
                    val dir = if (distance < 0f) -1f else 1f
                    val count = if (e.weapon == 2) 3 else if (e.weapon == 3) 5 else 1
                    for (n in 0 until count) enemyShots.add(Shot(e.x, e.y - 25f + n * 5f, dir, 2.8f, true))
                    e.cooldown = when (e.kind) { 1 -> 2.2f; 2 -> 1.6f; else -> 1.05f }
                }
                if (abs(distance) < (if (e.kind == 3) 78f else 39f) && hurtCooldown <= 0f) hurt(e.damage)
            }
        }

        val shotIterator = shots.iterator()
        while (shotIterator.hasNext()) {
            val s = shotIterator.next()
            s.x += s.dir * (if (selectedHero == 2) 820f else if (selectedHero == 1) 700f else 590f) * dt; s.life -= dt
            val hit = enemies.firstOrNull { it.alive && abs(it.x - s.x) < (if (it.kind >= 3) 72f else if (it.kind == 2) 58f else 30f) && abs(it.y - s.y) < 65f }
            if (hit != null) {
                hit.hp -= if (selectedHero == 0) 4 else if (selectedHero == 2) 3 else 2
                if (hit.hp <= 0) defeat(hit)
                shotIterator.remove()
            } else if (s.life <= 0f || s.x < 0f || s.x > worldWidth) shotIterator.remove()
        }
        val enemyIterator = enemyShots.iterator()
        while (enemyIterator.hasNext()) {
            val s = enemyIterator.next()
            s.x += s.dir * 250f * dt; s.life -= dt
            if (abs(s.x - px) < 25f && abs(s.y - (py + 20f)) < 38f && hurtCooldown <= 0f) {
                hurt(12); enemyIterator.remove()
            } else if (s.life <= 0f || s.x < 0f || s.x > worldWidth) enemyIterator.remove()
        }
        pickups.filter { !it.taken }.forEach { item ->
            if (abs(item.x - px) < 30f && abs(item.y - (py + 20f)) < 55f) {
                item.taken = true
                if (item.kind == 0) { coins += 1; score += 100; say("+1 COIN") }
                else { hp = (hp + 30).coerceAtMost(100); say("HEALTH RESTORED") }
            }
        }
        val nextStage = (px / 1200f).toInt().coerceIn(0, 5)
        if (nextStage != stage) say(listOf("GREEN WILDS", "MOON CAVES", "ASHEN FORT", "FROST PEAK", "SHADOW CITY", "IRON CITADEL")[nextStage])
        stage = nextStage
        if (px > 7100f && enemies.none { it.alive }) { won = true; say("THE REALM IS SAVED!") }
        if (px > 6600f && enemies.any { it.alive && it.kind == 3 }) say("FINAL BOSS: THE IRON WARLORD!")
    }

    private fun hurt(amount: Int) {
        if (hurtCooldown > 0f) return
        hp = (hp - amount).coerceAtLeast(0); hurtCooldown = 1f
        if (hp == 0) { gameOver = true; say("YOU HAVE FALLEN") }
    }

    private fun defeat(e: Enemy) {
        e.alive = false; score += when (e.kind) { 3 -> 15000; 2 -> 2500; else -> 250 }
        coins += when (e.kind) { 3 -> 50; 2 -> 10; else -> 2 }
        say(if (e.kind == 3) "IRON WARLORD DEFEATED!" else if (e.kind == 2) "ELITE DEFEATED! +10 COINS" else "ENEMY DEFEATED! +2 COINS")
    }

    private fun jump() {
        if (!gameOver && !won && grounded) { vy = -610f; grounded = false }
    }

    private fun attack() {
        if (gameOver || won || attackCooldown > 0f) return
        attackCooldown = .34f; attackFlash = .18f
        if (selectedHero == 2) {
            shots.add(Shot(px + facing * 25f, py + 5f, facing, 1.5f, false))
            say("RIFLE BURST!"); return
        }
        val target = enemies.firstOrNull { it.alive && (it.x - px) * facing in 0f..(if (selectedHero == 1) 155f else 105f) && abs(it.y - py) < 100f }
        if (target != null) { target.hp -= if (selectedHero == 0) 5 else 3; if (target.hp <= 0) defeat(target) else say(if (selectedHero == 0) "HEAVY SWORD STRIKE!" else "ARCANE SLASH!") }
        else say("ATTACK!")
    }

    private fun skill() {
        if (gameOver || won || skillCooldown > 0f) return
        val cost = if (selectedHero == 2) 18f else 25f
        if (mana < cost) { say("NOT ENOUGH ENERGY"); return }
        mana -= cost; skillCooldown = if (selectedHero == 1) .42f else .65f
        val speed = if (selectedHero == 2) 820f else if (selectedHero == 1) 700f else 590f
        shots.add(Shot(px + facing * 25f, py + 5f, facing, 2f, false))
        say(when (selectedHero) { 0 -> "EARTH SHATTER!"; 1 -> "ARCANE BLAST!"; else -> "GRENADE LAUNCHER!" })
    }

    private fun color(c: Canvas, col: Int, l: Float, t: Float, r: Float, b: Float) {
        paint.color = col; c.drawRect(l, t, r, b, paint)
    }
    private fun rect(c: Canvas, x: Float, y: Float, w: Float, h: Float, col: Int) = color(c, col, x, y, x + w, y + h)
    private fun text(c: Canvas, value: String, x: Float, y: Float, size: Float, col: Int = Color.WHITE) {
        paint.color = col; paint.textSize = size; paint.typeface = android.graphics.Typeface.create("monospace", android.graphics.Typeface.BOLD); c.drawText(value, x, y, paint)
    }

    private fun drawScene(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val sky = when (stage) { 0 -> Color.rgb(100,185,224); 1 -> Color.rgb(49,65,106); 2 -> Color.rgb(191,103,65); 3 -> Color.rgb(112,164,196); 4 -> Color.rgb(48,42,76); else -> Color.rgb(38,31,49) }
        c.drawColor(sky)
        drawBackground(c, w, h)
        c.save(); c.translate(-camera, 0f)
        drawGround(c, w, h)
        platforms.forEach { drawPlatform(c, it) }
        pickups.filter { !it.taken }.forEach { item -> drawPickup(c, item) }
        enemies.filter { it.alive }.forEach { drawEnemy(c, it) }
        shots.forEach { drawShot(c, it, false) }
        enemyShots.forEach { drawShot(c, it, true) }
        drawHero(c)
        c.restore()
        if (inMenu) drawMenu(c, w, h) else drawHud(c, w, h)
    }

    private fun drawBackground(c: Canvas, w: Float, h: Float) {
        // Distant parallax mountains
        val shift = camera * .18f
        for (i in -1..7) {
            val x = i * 390f - (shift % 390f)
            val base = ground - 55f
            val mountain = listOf(Color.rgb(71,139,111), Color.rgb(65,76,112), Color.rgb(135,72,61), Color.rgb(163,197,211), Color.rgb(69,56,98), Color.rgb(83,61,68))[stage]
            rect(c, x + 55f, base - 160f, 170f, 160f, mountain)
            rect(c, x + 25f, base - 110f, 230f, 110f, mountain)
            rect(c, x + 85f, base - 205f, 110f, 50f, mountain)
            rect(c, x + 105f, base - 235f, 70f, 30f, mountain)
            rect(c, x + 125f, base - 260f, 30f, 25f, mountain)
            val cloud = Color.argb(110, 255, 255, 255)
            rect(c, x + 25f, 85f + (i % 3) * 25f, 70f, 12f, cloud)
            rect(c, x + 45f, 73f + (i % 3) * 25f, 40f, 12f, cloud)
        }
        // Parallax trees and ruins
        for (i in -1..10) {
            val x = i * 250f - (camera * .42f % 250f)
            val trunk = if (stage == 0 || stage == 2) Color.rgb(105,67,42) else Color.rgb(48,48,64)
            val leaves = listOf(Color.rgb(34,112,66), Color.rgb(63,66,92), Color.rgb(137,66,49), Color.rgb(202,226,239), Color.rgb(75,57,104), Color.rgb(103,53,83))[stage]
            rect(c, x + 65f, ground - 135f, 18f, 135f, trunk)
            rect(c, x + 30f, ground - 185f, 90f, 55f, leaves)
            rect(c, x + 45f, ground - 205f, 60f, 25f, leaves)
            rect(c, x + 10f, ground - 160f, 35f, 35f, leaves)
            rect(c, x + 100f, ground - 160f, 35f, 35f, leaves)
        }
        // Tiny stars in later worlds
        if (stage > 0) for (i in 0..28) {
            val x = ((i * 173f - camera * .08f) % w + w) % w
            rect(c, x, 35f + (i * 47 % 150), 3f, 3f, Color.rgb(255, 238, 171))
        }
    }

    private fun drawGround(c: Canvas, w: Float, h: Float) {
        val top = listOf(Color.rgb(71,158,74), Color.rgb(83,105,121), Color.rgb(174,83,48), Color.rgb(188,220,232), Color.rgb(91,69,115), Color.rgb(105,78,70))[stage]
        val dirt = listOf(Color.rgb(105,70,48), Color.rgb(42,47,68), Color.rgb(83,48,39), Color.rgb(105,132,154), Color.rgb(36,31,58), Color.rgb(49,38,43))[stage]
        rect(c, camera - 2f, ground, w + 4f, h - ground + 20f, dirt)
        rect(c, camera - 2f, ground, w + 4f, 15f, top)
        for (x in (camera.toInt() / 48 * 48)..(camera.toInt() + w.toInt() + 48) step 48) {
            rect(c, x.toFloat(), ground + 22f, 24f, 5f, Color.argb(100, 25, 25, 30))
            rect(c, x + 28f, ground + 52f, 10f, 5f, Color.argb(80, 20, 20, 25))
        }
    }

    private fun drawPlatform(c: Canvas, p: Platform) {
        val stone = if (stage == 0) Color.rgb(119, 82, 54) else Color.rgb(82, 75, 91)
        rect(c, p.x, p.y, p.w, 17f, stone)
        rect(c, p.x, p.y, p.w, 5f, if (stage == 0) Color.rgb(87, 176, 76) else Color.rgb(150, 112, 112))
        for (i in 0 until (p.w / 28f).toInt()) rect(c, p.x + i * 28f + 5f, p.y + 9f, 12f, 4f, Color.argb(80, 20, 20, 25))
    }

    private fun drawPickup(c: Canvas, item: Pickup) {
        val bob = sin(animTime * 4f + item.x) * 4f
        if (item.kind == 0) {
            rect(c, item.x - 7f, item.y - 7f + bob, 14f, 14f, Color.rgb(255, 194, 43))
            rect(c, item.x - 4f, item.y - 10f + bob, 8f, 20f, Color.rgb(255, 229, 111))
            rect(c, item.x - 2f, item.y - 5f + bob, 4f, 10f, Color.rgb(180, 112, 24))
        } else {
            rect(c, item.x - 11f, item.y - 11f + bob, 22f, 22f, Color.rgb(220, 54, 74))
            rect(c, item.x - 3f, item.y - 8f + bob, 6f, 16f, Color.WHITE)
            rect(c, item.x - 8f, item.y - 3f + bob, 16f, 6f, Color.WHITE)
        }
    }

    private fun drawHero(c: Canvas) {
        val x = px; val y = py
        val blink = hurtCooldown > .0f && (animTime * 18f).toInt() % 2 == 0
        if (blink) return
        val bob = if (grounded && abs(joy) > .1f) (sin(animTime * 15f) * 3f) else 0f
        val skin = Color.rgb(245, 190, 139)
        val hair = if (selectedHero == 2) Color.rgb(47,53,60) else Color.rgb(61,39,34)
        val coat = when (selectedHero) { 0 -> Color.rgb(177,64,48); 1 -> Color.rgb(116,72,188); else -> Color.rgb(58,104,76) }
        val boot = Color.rgb(57, 43, 42)
        // cape
        rect(c, x - facing * 15f, y + 1f + bob, 9f, 23f, Color.rgb(176, 47, 58))
        // legs
        rect(c, x - 11f, y + 29f + bob, 9f, 12f, boot)
        rect(c, x + 2f, y + 29f - bob, 9f, 12f, boot)
        rect(c, x - 12f, y + 39f + bob, 12f, 5f, Color.rgb(30, 28, 38))
        rect(c, x + 1f, y + 39f - bob, 13f, 5f, Color.rgb(30, 28, 38))
        // torso and belt
        rect(c, x - 13f, y + 8f + bob, 26f, 23f, coat)
        rect(c, x - 13f, y + 25f + bob, 26f, 5f, Color.rgb(233, 174, 56))
        rect(c, x - 16f, y + 12f + bob, 5f, 15f, skin)
        rect(c, x + 11f, y + 12f + bob, 5f, 15f, skin)
        // face and hair
        rect(c, x - 11f, y - 12f + bob, 22f, 22f, skin)
        rect(c, x - 13f, y - 17f + bob, 26f, 9f, hair)
        if (selectedHero == 1) { rect(c, x - 15f, y - 24f + bob, 30f, 6f, Color.rgb(75,48,125)); rect(c, x - 8f, y - 28f + bob, 16f, 6f, Color.rgb(210,190,255)) }
        if (selectedHero == 2) { rect(c, x - 14f, y - 18f + bob, 28f, 5f, Color.rgb(54,75,58)); rect(c, x - 8f, y - 12f + bob, 16f, 4f, Color.rgb(35,45,37)) }
        rect(c, x - 13f, y - 9f + bob, 6f, 8f, hair)
        rect(c, x + facing * 5f, y - 4f + bob, 4f, 4f, Color.BLACK)
        rect(c, x - 3f, y + 2f + bob, 7f, 3f, Color.rgb(135, 58, 55))
        // sword and slash
        if (attackFlash > 0f) {
            rect(c, x + facing * 15f, y + 5f, facing * 35f, 5f, Color.rgb(245, 245, 255))
            rect(c, x + facing * 35f, y - 3f, facing * 5f, 20f, Color.rgb(111, 211, 255))
        } else if (selectedHero == 1) {
            rect(c, x + facing * 12f, y + 9f, 5f, 28f, Color.rgb(115,77,171))
            rect(c, x + facing * 10f, y + 5f, 10f, 7f, Color.rgb(221,202,255))
            rect(c, x + facing * 17f, y + 16f, 16f, 4f, Color.rgb(109,211,255))
        } else if (selectedHero == 2) {
            rect(c, x + facing * 13f, y + 15f, facing * 28f, 5f, Color.rgb(62,69,75))
            rect(c, x + facing * 36f, y + 12f, facing * 7f, 11f, Color.rgb(183,190,196))
            rect(c, x + facing * 17f, y + 20f, 6f, 12f, Color.rgb(70,55,43))
        } else {
            rect(c, x + facing * 15f, y + 17f, facing * 22f, 4f, Color.rgb(222,226,237))
            rect(c, x + facing * 31f, y + 11f, facing * 5f, 16f, Color.rgb(126,85,53))
        }
    }

    private fun drawEnemy(c: Canvas, e: Enemy) {
        val x = e.x; val y = e.y
        if (e.kind >= 3) {
            // Final boss: armored warlord with layered armor and a boss health bar
            rect(c, x - 43f, y - 80f, 86f, 80f, Color.rgb(92, 64, 60))
            rect(c, x - 34f, y - 94f, 68f, 24f, Color.rgb(130, 96, 82))
            rect(c, x - 25f, y - 63f, 15f, 14f, Color.rgb(255, 80, 58))
            rect(c, x + 10f, y - 63f, 15f, 14f, Color.rgb(255, 80, 58))
            rect(c, x - 58f, y - 110f, 116f, 8f, Color.rgb(40,25,30))
            rect(c, x - 58f, y - 110f, 116f * e.hp / e.maxHp.toFloat(), 8f, Color.rgb(238,55,62))
            rect(c, x + 38f, y - 48f, 27f, 8f, Color.rgb(75,78,88))
            rect(c, x - 55f, y - 43f, 22f, 12f, Color.rgb(61,65,77))
            rect(c, x - 67f, y - 40f, 17f, 6f, Color.rgb(183,112,65))
        } else {
            val body = when (e.kind) { 0 -> Color.rgb(56, 199, 117); 1 -> Color.rgb(177, 85, 199); else -> Color.rgb(190, 90, 52) }
            rect(c, x - 19f, y - 27f, 38f, 27f, body)
            rect(c, x - 13f, y - 35f, 26f, 12f, body)
            rect(c, x - 11f, y - 23f, 5f, 7f, Color.WHITE)
            rect(c, x + 6f, y - 23f, 5f, 7f, Color.WHITE)
            rect(c, x - 9f, y - 21f, 3f, 5f, Color.BLACK)
            rect(c, x + 8f, y - 21f, 3f, 5f, Color.BLACK)
            rect(c, x - 15f, y - 39f, 30f, 3f, Color.rgb(55, 36, 46))
            rect(c, x - 15f, y - 39f, 30f * e.hp / e.maxHp.toFloat(), 3f, Color.rgb(236, 71, 77))
            // Weapon silhouettes: claws, rifle, staff or heavy cannon.
            when (e.weapon) {
                1 -> { rect(c, x + e.dir * 14f, y - 24f, 22f, 5f, Color.rgb(65, 68, 80)); rect(c, x + e.dir * 29f, y - 27f, 5f, 11f, Color.rgb(255, 197, 78)) }
                2 -> { rect(c, x + e.dir * 13f, y - 34f, 7f, 23f, Color.rgb(115, 76, 166)); rect(c, x + e.dir * 10f, y - 39f, 13f, 7f, Color.rgb(104, 210, 255)) }
            }
        }
    }

    private fun drawShot(c: Canvas, s: Shot, hostile: Boolean) {
        val col = if (hostile) Color.rgb(255, 92, 77) else Color.rgb(86, 220, 255)
        rect(c, s.x - 8f, s.y - 5f, 16f, 10f, col)
        rect(c, s.x - 3f, s.y - 9f, 7f, 18f, Color.WHITE)
    }


    private fun drawMenu(c: Canvas, w: Float, h: Float) {
        c.drawColor(Color.rgb(17, 24, 43))
        // Layered pixel-art title backdrop.
        for (i in 0..8) {
            val x = i * (w / 8f)
            rect(c, x, h * .48f, w / 8f + 2f, h * .52f, Color.rgb(29 + i * 2, 48 + i, 67 + i * 3))
            rect(c, x + 18f, h * .40f, 12f, h * .20f, Color.rgb(42, 75, 72))
            rect(c, x + 8f, h * .37f, 34f, 18f, Color.rgb(45, 101, 73))
            rect(c, x + 23f, h * .33f, 18f, 12f, Color.rgb(64, 128, 83))
        }
        for (i in 0..38) rect(c, (i * 97f) % w, (i * 43f) % (h * .42f), 3f, 3f, Color.rgb(255, 224, 153))
        text(c, "TINY QUEST", w * .31f, h * .19f, 38f, Color.rgb(255, 220, 125))
        text(c, "REALMS OF THE SHATTERED CROWN", w * .29f, h * .25f, 13f, Color.rgb(174, 208, 235))
        text(c, "CHOOSE YOUR HERO", w * .40f, h * .39f, 15f, Color.WHITE)
        val names = listOf("WARRIOR", "WIZARD", "MILITARY")
        val desc = listOf("HIGH HP  •  HEAVY MELEE", "ARCANE POWER  •  FAST MAGIC", "RIFLE  •  TACTICAL DAMAGE")
        val colors = listOf(Color.rgb(163,65,57), Color.rgb(111,75,171), Color.rgb(57,111,78))
        for (i in 0..2) {
            val left = i * (w / 3f) + 12f
            val cardW = w / 3f - 24f
            val top = h * .44f
            rect(c, left, top, cardW, h * .22f, if (selectedHero == i) Color.rgb(227,184,83) else Color.rgb(57,69,91))
            rect(c, left + 4f, top + 4f, cardW - 8f, h * .22f - 8f, Color.rgb(25,34,53))
            rect(c, left + cardW / 2f - 17f, top + 18f, 34f, 42f, colors[i])
            rect(c, left + cardW / 2f - 13f, top + 7f, 26f, 22f, Color.rgb(239,190,145))
            if (i == 1) rect(c, left + cardW / 2f - 20f, top + 2f, 40f, 9f, Color.rgb(90,62,145))
            if (i == 2) rect(c, left + cardW / 2f - 20f, top + 4f, 40f, 8f, Color.rgb(52,82,56))
            text(c, names[i], left + 18f, top + h * .15f, 15f, if (selectedHero == i) Color.rgb(255,222,130) else Color.WHITE)
            text(c, desc[i], left + 10f, top + h * .19f, 9f, Color.rgb(181,199,220))
        }
        val startW = min(250f, w * .34f)
        rect(c, w / 2f - startW / 2f, h * .75f, startW, 44f, Color.rgb(197,143,54))
        rect(c, w / 2f - startW / 2f + 4f, h * .75f + 4f, startW - 8f, 36f, Color.rgb(112,68,42))
        text(c, "TAP TO START", w / 2f - 57f, h * .75f + 28f, 17f, Color.WHITE)
        text(c, "6 STAGES  •  WEAPON CLASSES  •  FINAL BOSS", w * .31f, h * .91f, 12f, Color.rgb(167,190,217))
    }

    private fun drawHud(c: Canvas, w: Float, h: Float) {
        rect(c, 12f, 12f, 244f, 82f, Color.argb(215, 19, 25, 39))
        rect(c, 16f, 16f, 236f, 74f, Color.argb(170, 54, 69, 94))
        text(c, "TINY QUEST", 27f, 38f, 18f, Color.rgb(255, 224, 127))
        text(c, listOf("WARRIOR", "WIZARD", "MILITARY")[selectedHero], 188f, 36f, 9f, Color.rgb(180,205,235))
        text(c, "HP", 27f, 57f, 10f)
        rect(c, 51f, 49f, 125f, 9f, Color.rgb(67, 38, 50))
        rect(c, 51f, 49f, 125f * hp / maxHp.toFloat(), 9f, Color.rgb(235, 75, 80))
        text(c, "MP", 27f, 77f, 10f)
        rect(c, 51f, 68f, 125f, 8f, Color.rgb(39, 48, 72))
        rect(c, 51f, 68f, 125f * mana / 100f, 8f, Color.rgb(66, 185, 245))
        text(c, "★ $score", 188f, 57f, 12f, Color.rgb(255, 215, 95))
        text(c, "¢ $coins", 188f, 77f, 12f, Color.rgb(255, 215, 95))
        // Stage marker
        text(c, listOf("GREEN WILDS", "MOON CAVES", "ASHEN FORT", "FROST PEAK", "SHADOW CITY", "IRON CITADEL")[stage], w - 205f, 28f, 12f, Color.WHITE)
        if (messageTimer > 0f) {
            val tw = paint.apply { textSize = 13f }.measureText(message)
            rect(c, w / 2f - tw / 2f - 15f, 42f, tw + 30f, 26f, Color.argb(185, 20, 26, 39))
            text(c, message, w / 2f - tw / 2f, 60f, 13f, Color.rgb(255, 235, 171))
        }
        // Touch controls
        val jy = h - 94f
        paint.color = Color.argb(110, 12, 20, 35); c.drawCircle(94f, jy, 58f, paint)
        paint.color = Color.argb(210, 222, 231, 244); c.drawCircle(94f + joy * 32f, jy, 25f, paint)
        drawButton(c, w - 205f, h - 78f, "JUMP", Color.rgb(72, 134, 206))
        drawButton(c, w - 103f, h - 78f, "HIT", Color.rgb(195, 75, 83))
        drawButton(c, w - 103f, h - 178f, "MAGIC", Color.rgb(111, 78, 190))
        if (gameOver || won) {
            rect(c, 0f, 0f, w, h, Color.argb(220, 8, 12, 24))
            text(c, if (won) "WORLD CLEARED!" else "GAME OVER", w * .34f, h * .43f, 31f, Color.rgb(255, 221, 128))
            text(c, "TAP ANYWHERE TO PLAY AGAIN", w * .29f, h * .55f, 17f)
            text(c, "SCORE $score    COINS $coins", w * .38f, h * .64f, 14f, Color.rgb(151, 218, 255))
        }
    }

    private fun drawButton(c: Canvas, x: Float, y: Float, label: String, col: Int) {
        paint.color = Color.argb(125, 10, 15, 28); c.drawCircle(x, y, 42f, paint)
        paint.color = col; c.drawCircle(x, y, 34f, paint)
        rect(c, x - 22f, y - 4f, 44f, 2f, Color.argb(75, 255, 255, 255))
        val size = if (label == "MAGIC") 10f else 12f
        paint.textSize = size
        val tw = paint.measureText(label)
        text(c, label, x - tw / 2f, y + 5f, size)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && inMenu) {
            val x = event.x; val y = event.y
            val cardW = width / 3f
            if (y > height * .70f) { reset(); inMenu = false; say("THE QUEST BEGINS!") }
            else selectedHero = when { x < cardW -> 0; x < cardW * 2f -> 1; else -> 2 }
            invalidate(); return true
        }
        if ((gameOver || won) && event.actionMasked == MotionEvent.ACTION_DOWN) { reset(); inMenu = true; invalidate(); return true }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                joy = 0f
                for (i in 0 until event.pointerCount) {
                    val x = event.getX(i); val y = event.getY(i)
                    if (x < width * .34f && y > height * .55f) joy = ((x - 94f) / 54f).coerceIn(-1f, 1f)
                }
                if (event.actionMasked != MotionEvent.ACTION_MOVE) {
                    val x = event.getX(event.actionIndex); val y = event.getY(event.actionIndex)
                    if (x > width - 155f && y > height - 230f && y < height - 120f) skill()
                    else if (x > width - 155f && y > height - 125f) attack()
                    else if (x > width - 255f && x < width - 150f && y > height - 125f) jump()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> {
                joy = 0f
                for (i in 0 until event.pointerCount) {
                    if (i == event.actionIndex) continue
                    val x = event.getX(i); val y = event.getY(i)
                    if (x < width * .34f && y > height * .55f) joy = ((x - 94f) / 54f).coerceIn(-1f, 1f)
                }
            }
        }
        invalidate()
        return true
    }
}
