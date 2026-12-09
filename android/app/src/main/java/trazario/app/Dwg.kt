package trazario.app

import trazario.core.Plano

/** Puente al escritor DWG del núcleo. */
object Dwg {
    val disponible: Boolean get() = trazario.core.EscritorDwg.LISTO
    fun escribir(pl: Plano): ByteArray = trazario.core.EscritorDwg.escribir(pl)
}
