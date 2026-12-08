package trazario.core

/** Escritor DWG R2000 (AC1015). Mientras no esté validado, la app no lo ofrece. */
object EscritorDwg {
    const val LISTO = false
    fun escribir(pl: Plano): ByteArray = throw UnsupportedOperationException("DWG aún no disponible")
}
