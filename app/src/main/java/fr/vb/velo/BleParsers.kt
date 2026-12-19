package fr.vb.velo

/**
 * Décodage des mesures Bluetooth LE standard.
 * Aucune dépendance Android : testable seul.
 */
object BleParsers {

    /** Heart Rate Measurement (0x2A37) → bpm, ou null si trame invalide. */
    fun heartRate(data: ByteArray): Int? {
        if (data.isEmpty()) return null
        val flags = data[0].toInt() and 0xFF
        val uint16 = flags and 0x01 != 0
        return if (uint16) {
            if (data.size < 3) null else u16(data, 1)
        } else {
            if (data.size < 2) null else data[1].toInt() and 0xFF
        }
    }

    /** Données pédalier extraites d'une trame CSC Measurement (0x2A5B). */
    data class Crank(val revolutions: Int, val eventTime1024: Int)

    /** CSC Measurement → compteur de tours de pédalier + horodatage (1/1024 s), ou null. */
    fun crank(data: ByteArray): Crank? {
        if (data.isEmpty()) return null
        val flags = data[0].toInt() and 0xFF
        val wheelPresent = flags and 0x01 != 0
        val crankPresent = flags and 0x02 != 0
        if (!crankPresent) return null
        val offset = 1 + if (wheelPresent) 6 else 0
        if (data.size < offset + 4) return null
        return Crank(u16(data, offset), u16(data, offset + 2))
    }

    private fun u16(d: ByteArray, i: Int) = (d[i].toInt() and 0xFF) or ((d[i + 1].toInt() and 0xFF) shl 8)
}

/**
 * Calcule la cadence (tr/min) à partir des trames successives du capteur.
 * Les compteurs sont sur 16 bits et repartent à zéro : on calcule les écarts modulo 65536.
 */
class CadenceCalculator(private val staleMs: Long = 3000) {
    private var last: BleParsers.Crank? = null
    private var lastChangeAt = 0L
    var rpm: Int = 0
        private set

    /** Ajoute une trame reçue à l'instant [nowMs]. Renvoie la cadence courante. */
    fun update(c: BleParsers.Crank, nowMs: Long): Int {
        val prev = last
        last = c
        if (prev == null) {
            lastChangeAt = nowMs
            return rpm
        }
        val dRevs = (c.revolutions - prev.revolutions) and 0xFFFF
        val dTime = (c.eventTime1024 - prev.eventTime1024) and 0xFFFF
        if (dRevs == 0 || dTime == 0) {
            // Pas de nouveau tour : le capteur répète sa dernière valeur.
            return currentRpm(nowMs)
        }
        val value = dRevs * 60.0 * 1024.0 / dTime
        // Filtre les aberrations (reprise après longue pause, trame corrompue).
        if (value in 1.0..250.0) rpm = Math.round(value).toInt()
        lastChangeAt = nowMs
        return rpm
    }

    /** Cadence à afficher : 0 si plus aucun tour depuis [staleMs]. */
    fun currentRpm(nowMs: Long): Int {
        if (nowMs - lastChangeAt > staleMs) rpm = 0
        return rpm
    }

    fun reset() {
        last = null
        rpm = 0
    }
}
