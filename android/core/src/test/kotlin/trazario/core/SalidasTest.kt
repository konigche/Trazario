package trazario.core

import org.junit.jupiter.api.Test
import java.io.File

/** Escribe archivos de ejemplo en build/salidas para revisarlos con herramientas externas (ezdxf, LibreDWG). */
class SalidasTest {
    @Test fun ejemplos() {
        val dir = File("build/salidas").apply { mkdirs() }
        for (ref in listOf("i", "c", "e")) {
            val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0)
            for (s in A.shapes) s.refs = MutableList(segN(s)) { ref }
            A.computeAtt()
            File(dir, "ejemplo-$ref.dxf").writeText(buildDXF(A))
        }
        // una L pegada a la esquina de un cuarto (#6) y un muro en T sobre el arco (#7)
        val A = Plano(rnd = mulberry32(1)); A.arrancar(1100.0, 820.0)
        A.shapes.add(Forma(4, false, mutableListOf(Pt(0.0, 4.2), Pt(-2.0, 4.2)), mutableListOf(0.0), mutableListOf(.15), mutableListOf(false), 3.0))
        val k = arcInfo(A.shapes[0].pts[1], A.shapes[0].pts[2], A.shapes[0].bulge[1])
        A.shapes.add(Forma(5, false, mutableListOf(k.M, Pt(k.M.x + 2, k.M.y)), mutableListOf(0.0), mutableListOf(.12), mutableListOf(false), 4.0))
        A.nextId = 6; A.computeAtt()
        File(dir, "uniones.dxf").writeText(buildDXF(A))
        A.fit(); png(A, File(dir, "uniones.png"))
        for (ref in listOf("i", "e")) {
            val B = Plano(rnd = mulberry32(1)); B.arrancar(1100.0, 820.0)
            for (s in B.shapes) s.refs = MutableList(segN(s)) { ref }; B.computeAtt(); png(B, File(dir, "ejemplo-$ref.png"))
        }
        val C = Plano(rnd = mulberry32(1), compat = true); C.arrancar(1100.0, 820.0); png(C, File(dir, "ejemplo-web.png"))
        val D = Plano(rnd = mulberry32(1)); D.arrancar(1100.0, 820.0); D.openPad(1, 2); png(D, File(dir, "ejemplo-teclado.png"))
    }

    private fun png(A: Plano, f: File) { val l = LienzoJava2D(1100, 820, 1.0); A.pintar(l); javax.imageio.ImageIO.write(l.img, "png", f) }
}
