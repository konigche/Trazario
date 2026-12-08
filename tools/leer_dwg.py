#!/usr/bin/env python3
"""Lector y verificador de DWG R2000 (AC1015), escrito para probar el escritor de Trazario.

Lee el archivo completo y revisa todo lo que AutoCAD revisa al abrir:
  - encabezado de archivo, localizadores de sección y su CRC,
  - variables de encabezado (todas, en orden) con centinelas y CRC,
  - clases, mapa de objetos (CRC por bloque) y cada objeto (CRC, tamaño, tamaño en bits),
  - que cada objeto consuma exactamente sus bits de datos y que sus handles estén completos,
  - que todo handle referido exista y tenga el tipo esperado.

Uso:  python3 tools/leer_dwg.py archivo.dwg [--volcar]
Sale con código 1 si encuentra cualquier error.
"""
import struct
import sys

CRC_TABLA = []
for _i in range(256):
    _c = _i
    for _ in range(8):
        _c = (_c >> 1) ^ 0xA001 if _c & 1 else _c >> 1
    CRC_TABLA.append(_c)


def crc16(datos, semilla):
    for b in datos:
        semilla = (semilla >> 8) ^ CRC_TABLA[(semilla ^ b) & 0xFF]
    return semilla & 0xFFFF


class ErrorDwg(Exception):
    pass


class Bits:
    """Lectura de un flujo de bits DWG (bit más significativo primero)."""

    def __init__(self, datos, inicio_bit=0, fin_bit=None):
        self.d = datos
        self.p = inicio_bit
        self.fin = len(datos) * 8 if fin_bit is None else fin_bit

    def b(self):
        if self.p >= self.fin:
            raise ErrorDwg(f"lectura más allá del final (bit {self.p} de {self.fin})")
        v = (self.d[self.p >> 3] >> (7 - (self.p & 7))) & 1
        self.p += 1
        return v

    def bits(self, n):
        v = 0
        for _ in range(n):
            v = (v << 1) | self.b()
        return v

    def rc(self):
        return self.bits(8)

    def bytes_(self, n):
        return bytes(self.rc() for _ in range(n))

    def rs(self):
        return struct.unpack("<H", self.bytes_(2))[0]

    def rss(self):
        return struct.unpack("<h", self.bytes_(2))[0]

    def rl(self):
        return struct.unpack("<I", self.bytes_(4))[0]

    def rd(self):
        return struct.unpack("<d", self.bytes_(8))[0]

    def bb(self):
        return self.bits(2)

    def bs(self):
        c = self.bb()
        if c == 0:
            return self.rs()
        if c == 1:
            return self.rc()
        if c == 2:
            return 0
        return 256

    def bss(self):
        v = self.bs()
        return v - 0x10000 if v >= 0x8000 else v

    def bl(self):
        c = self.bb()
        if c == 0:
            return self.rl()
        if c == 1:
            return self.rc()
        if c == 2:
            return 0
        raise ErrorDwg("BL con código 11")

    def bd(self):
        c = self.bb()
        if c == 0:
            return self.rd()
        if c == 1:
            return 1.0
        if c == 2:
            return 0.0
        raise ErrorDwg("BD con código 11")

    def dd(self, defecto):
        c = self.bb()
        if c == 0:
            return defecto
        raw = bytearray(struct.pack("<d", defecto))
        if c == 1:
            raw[0:4] = self.bytes_(4)
        elif c == 2:
            raw[4:6] = self.bytes_(2)
            raw[0:4] = self.bytes_(4)
        else:
            return self.rd()
        return struct.unpack("<d", bytes(raw))[0]

    def bt(self):
        return 0.0 if self.b() else self.bd()

    def be(self):
        if self.b():
            return (0.0, 0.0, 1.0)
        return (self.bd(), self.bd(), self.bd())

    def rd2(self):
        return (self.rd(), self.rd())

    def rd3(self):
        return (self.rd(), self.rd(), self.rd())

    def bd2(self):
        return (self.bd(), self.bd())

    def bd3(self):
        return (self.bd(), self.bd(), self.bd())

    def t(self):
        n = self.bs()
        return self.bytes_(n).decode("cp1252").rstrip("\0")

    def h(self):
        code = self.bits(4)
        n = self.bits(4)
        v = 0
        for _ in range(n):
            v = (v << 8) | self.rc()
        return (code, v)

    def cmc(self):
        return self.bs()

    def mc_bytes(self, datos, pos, con_signo):
        raise NotImplementedError


def mc(datos, pos, con_signo=True):
    """Modular char alineado a byte. Devuelve (valor, nueva_pos)."""
    v = 0
    sh = 0
    while True:
        b = datos[pos]
        pos += 1
        if b & 0x80:
            v |= (b & 0x7F) << sh
            sh += 7
            continue
        if con_signo:
            neg = b & 0x40
            v |= (b & 0x3F) << sh
            if neg:
                v = -v
        else:
            v |= (b & 0x7F) << sh
        return v, pos


def ms(datos, pos):
    v = 0
    sh = 0
    while True:
        w = datos[pos] | (datos[pos + 1] << 8)
        pos += 2
        if w & 0x8000:
            v |= (w & 0x7FFF) << sh
            sh += 15
            continue
        v |= w << sh
        return v, pos


CENT_HDR_INI = bytes.fromhex("CF7B1F23FDDE38A95F7C68B84E6D335F")
CENT_HDR_FIN = bytes.fromhex("3084E0DC0221C756A0839747B192CCA0")
CENT_CLS_INI = bytes.fromhex("8DA1C4B8C4A9F8C5C0DCF45FE7CFB68A")
CENT_CLS_FIN = bytes.fromhex("725E3B473B56073A3F230BA018304975")
CENT_ARCH_FIN = bytes.fromhex("95A04E2899821AE55E41E05F9D3A4D00")
CENT_2DO_INI = bytes.fromhex("D4 7B 21 CE 28 93 9F BF 53 24 40 09 12 3C AA 01".replace(" ", ""))
CENT_2DO_FIN = bytes.fromhex("2B 84 DE 31 D7 6C 60 40 AC DB BF F6 ED C3 55 FE".replace(" ", ""))
MAGIA_SECCIONES = {3: 0xA598, 4: 0x8101, 5: 0x3CC4, 6: 0x8461}

TIPOS = {
    1: "TEXT", 2: "ATTRIB", 3: "ATTDEF", 4: "BLOCK", 5: "ENDBLK", 6: "SEQEND", 7: "INSERT",
    8: "MINSERT", 10: "VERTEX_2D", 11: "VERTEX_3D", 12: "VERTEX_MESH", 13: "VERTEX_PFACE",
    14: "VERTEX_PFACE_FACE", 15: "POLYLINE_2D", 16: "POLYLINE_3D", 17: "ARC", 18: "CIRCLE",
    19: "LINE", 20: "DIMENSION_ORDINATE", 21: "DIMENSION_LINEAR", 22: "DIMENSION_ALIGNED",
    23: "DIMENSION_ANG3PT", 24: "DIMENSION_ANG2LN", 25: "DIMENSION_RADIUS",
    26: "DIMENSION_DIAMETER", 27: "POINT", 28: "3DFACE", 29: "POLYLINE_PFACE",
    30: "POLYLINE_MESH", 31: "SOLID", 32: "TRACE", 33: "SHAPE", 34: "VIEWPORT", 35: "ELLIPSE",
    36: "SPLINE", 37: "REGION", 38: "3DSOLID", 39: "BODY", 40: "RAY", 41: "XLINE",
    42: "DICTIONARY", 43: "OLEFRAME", 44: "MTEXT", 45: "LEADER", 46: "TOLERANCE", 47: "MLINE",
    48: "BLOCK_CONTROL", 49: "BLOCK_HEADER", 50: "LAYER_CONTROL", 51: "LAYER",
    52: "STYLE_CONTROL", 53: "STYLE", 56: "LTYPE_CONTROL", 57: "LTYPE", 60: "VIEW_CONTROL",
    61: "VIEW", 62: "UCS_CONTROL", 63: "UCS", 64: "VPORT_CONTROL", 65: "VPORT",
    66: "APPID_CONTROL", 67: "APPID", 68: "DIMSTYLE_CONTROL", 69: "DIMSTYLE",
    70: "VX_CONTROL", 71: "VX_TABLE_RECORD", 72: "GROUP", 73: "MLINESTYLE", 74: "OLE2FRAME",
    76: "LONG_TRANSACTION", 77: "LWPOLYLINE", 78: "HATCH", 79: "XRECORD", 80: "PLACEHOLDER",
    81: "VBA_PROJECT", 82: "LAYOUT",
}
ENTIDADES = {1, 2, 3, 4, 5, 6, 7, 8, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24,
             25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 43, 44, 45, 46,
             47, 74, 77, 78}

# Orden de variables de encabezado R2000 (tomado del cargador DWG de ezdxf, licencia MIT).
VARS_R2000 = [
    ("UNKNOWN", "BD"),
    ("UNKNOWN", "BD"),
    ("UNKNOWN", "BD"),
    ("UNKNOWN", "BD"),
    ("UNKNOWN", "TV"),
    ("UNKNOWN", "TV"),
    ("UNKNOWN", "TV"),
    ("UNKNOWN", "TV"),
    ("UNKNOWN", "BL"),
    ("UNKNOWN", "BL"),
    ("CURRENT_VIEWPORT_ENTITY_HEADER", "H"),
    ("DIMASO", "B"),
    ("DIMSHO", "B"),
    ("PLINEGEN", "B"),
    ("ORTHOMODE", "B"),
    ("REGENMODE", "B"),
    ("FILLMODE", "B"),
    ("QTEXTMODE", "B"),
    ("PSLTSCALE", "B"),
    ("LIMCHECK", "B"),
    ("USRTIMER", "B"),
    ("SKPOLY", "B"),
    ("ANGDIR", "B"),
    ("SPLFRAME", "B"),
    ("MIRRTEXT", "B"),
    ("WORLDVIEW", "B"),
    ("TILEMODE", "B"),
    ("PLIMCHECK", "B"),
    ("VISRETAIN", "B"),
    ("DISPSILH", "B"),
    ("PELLIPSE", "B"),
    ("PROXYGRAPHICS", "BS"),
    ("TREEDEPTH", "BS"),
    ("LUNITS", "BS"),
    ("LUPREC", "BS"),
    ("AUNITS", "BS"),
    ("AUPREC", "BS"),
    ("ATTMODE", "BS"),
    ("PDMODE", "BS"),
    ("USERI1", "BS"),
    ("USERI2", "BS"),
    ("USERI3", "BS"),
    ("USERI4", "BS"),
    ("USERI5", "BS"),
    ("SPLINESEGS", "BS"),
    ("SURFU", "BS"),
    ("SURFV", "BS"),
    ("SURFTYPE", "BS"),
    ("SURFTAB1", "BS"),
    ("SURFTAB2", "BS"),
    ("SPLINETYPE", "BS"),
    ("SHADEDGE", "BS"),
    ("SHADEDIF", "BS"),
    ("UNITMODE", "BS"),
    ("MAXACTVP", "BS"),
    ("ISOLINES", "BS"),
    ("CMLJUST", "BS"),
    ("TEXTQLTY", "BS"),
    ("LTSCALE", "BD"),
    ("TEXTSIZE", "BD"),
    ("TRACEWID", "BD"),
    ("SKETCHINC", "BD"),
    ("FILLETRAD", "BD"),
    ("THICKNESS", "BD"),
    ("ANGBASE", "BD"),
    ("PDSIZE", "BD"),
    ("PLINEWID", "BD"),
    ("USERR1", "BD"),
    ("USERR2", "BD"),
    ("USERR3", "BD"),
    ("USERR4", "BD"),
    ("USERR5", "BD"),
    ("CHAMFERA", "BD"),
    ("CHAMFERB", "BD"),
    ("CHAMFERC", "BD"),
    ("CHAMFERD", "BD"),
    ("FACETRES", "BD"),
    ("CMLSCALE", "BD"),
    ("CELTSCALE", "BD"),
    ("MENUNAME", "TV"),
    ("TDCREATE", "BL"),
    ("TDCREATE", "BL"),
    ("TDUPDATE", "BL"),
    ("TDUPDATE", "BL"),
    ("TDINDWG", "BL"),
    ("TDINDWG", "BL"),
    ("TDUSRTIMER", "BL"),
    ("TDUSRTIMER", "BL"),
    ("CECOLOR", "CMC"),
    ("HANDSEED", "H"),
    ("CLAYER", "H"),
    ("TEXTSTYLE", "H"),
    ("CELTYPE", "H"),
    ("DIMSTYLE", "H"),
    ("CMLSTYLE", "H"),
    ("PSVPSCALE", "BD"),
    ("PINSBASE", "3BD"),
    ("PEXTMIN", "3BD"),
    ("PEXTMAX", "3BD"),
    ("PLIMMIN", "2RD"),
    ("PLIMMAX", "2RD"),
    ("PELEVATION", "BD"),
    ("PUCSORG", "3BD"),
    ("PUCSXDIR", "3BD"),
    ("PUCSYDIR", "3BD"),
    ("PUCSNAME", "H"),
    ("PUCSORTHOREF", "H"),
    ("PUCSORTHOVIEW", "BS"),
    ("PUCSBASE", "H"),
    ("PUCSORGTOP", "3BD"),
    ("PUCSORGBOTTOM", "3BD"),
    ("PUCSORGLEFT", "3BD"),
    ("PUCSORGRIGHT", "3BD"),
    ("PUCSORGFRONT", "3BD"),
    ("PUCSORGBACK", "3BD"),
    ("INSBASE", "3BD"),
    ("EXTMIN", "3BD"),
    ("EXTMAX", "3BD"),
    ("LIMMIN", "2RD"),
    ("LIMMAX", "2RD"),
    ("ELEVATION", "BD"),
    ("UCSORG", "3BD"),
    ("UCSXDIR", "3BD"),
    ("UCSYDIR", "3BD"),
    ("UCSNAME", "H"),
    ("UCSORTHOREF", "H"),
    ("UCSORTHOVIEW", "BS"),
    ("UCSBASE", "H"),
    ("UCSORGTOP", "3BD"),
    ("UCSORGBOTTOM", "3BD"),
    ("UCSORGLEFT", "3BD"),
    ("UCSORGRIGHT", "3BD"),
    ("UCSORGFRONT", "3BD"),
    ("UCSORGBACK", "3BD"),
    ("DIMPOST", "TV"),
    ("DIMAPOST", "TV"),
    ("DIMSCALE", "BD"),
    ("DIMASZ", "BD"),
    ("DIMEXO", "BD"),
    ("DIMDLI", "BD"),
    ("DIMEXE", "BD"),
    ("DIMRND", "BD"),
    ("DIMDLE", "BD"),
    ("DIMTP", "BD"),
    ("DIMTM", "BD"),
    ("DIMTOL", "B"),
    ("DIMLIM", "B"),
    ("DIMTIH", "B"),
    ("DIMTOH", "B"),
    ("DIMSE1", "B"),
    ("DIMSE2", "B"),
    ("DIMTAD", "BS"),
    ("DIMZIN", "BS"),
    ("DIMAZIN", "BS"),
    ("DIMTXT", "BD"),
    ("DIMCEN", "BD"),
    ("DIMTSZ", "BD"),
    ("DIMALTF", "BD"),
    ("DIMLFAC", "BD"),
    ("DIMTVP", "BD"),
    ("DIMTFAC", "BD"),
    ("DIMGAP", "BD"),
    ("DIMALTRND", "BD"),
    ("DIMALT", "B"),
    ("DIMALTD", "BS"),
    ("DIMTOFL", "B"),
    ("DIMSAH", "B"),
    ("DIMTIX", "B"),
    ("DIMSOXD", "B"),
    ("DIMCLRD", "CMC"),
    ("DIMCLRE", "CMC"),
    ("DIMCLRT", "CMC"),
    ("DIMADEC", "BS"),
    ("DIMDEC", "BS"),
    ("DIMTDEC", "BS"),
    ("DIMALTU", "BS"),
    ("DIMALTTD", "BS"),
    ("DIMAUNIT", "BS"),
    ("DIMFRAC", "BS"),
    ("DIMLUNIT", "BS"),
    ("DIMDSEP", "BS"),
    ("DIMTMOVE", "BS"),
    ("DIMJUST", "BS"),
    ("DIMSD1", "B"),
    ("DIMSD2", "B"),
    ("DIMTOLJ", "BS"),
    ("DIMTZIN", "BS"),
    ("DIMALTZ", "BS"),
    ("DIMALTTZ", "BS"),
    ("DIMUPT", "B"),
    ("DIMATFIT", "BS"),
    ("DIMTXSTY", "H"),
    ("DIMLDRBLK", "H"),
    ("DIMBLK", "H"),
    ("DIMBLK1", "H"),
    ("DIMBLK2", "H"),
    ("DIMLWD", "BS"),
    ("DIMLWE", "BS"),
    ("BLOCK_CONTROL_OBJECT", "H"),
    ("LAYER_CONTROL_OBJECT", "H"),
    ("STYLE_CONTROL_OBJECT", "H"),
    ("LINETYPE_CONTROL_OBJECT", "H"),
    ("VIEW_CONTROL_OBJECT", "H"),
    ("UCS_CONTROL_OBJECT", "H"),
    ("VPORT_CONTROL_OBJECT", "H"),
    ("APPID_CONTROL_OBJECT", "H"),
    ("DIMSTYLE_CONTROL_OBJECT", "H"),
    ("VIEWPORT_ENTITY_HEADER_CONTROL_OBJECT", "H"),
    ("ACAD_GROUP_DICTIONARY", "H"),
    ("ACAD_MLINESTYLE_DICTIONARY", "H"),
    ("ROOT_DICTIONARY", "H"),
    ("TSTACKALIGN", "BS"),
    ("TSTACKSIZE", "BS"),
    ("HYPERLINKBASE", "TV"),
    ("STYLESHEET", "TV"),
    ("LAYOUTS_DICTIONARY", "H"),
    ("PLOTSETTINGS_DICTIONARY", "H"),
    ("PLOTSTYLES_DICTIONARY", "H"),
    ("R2000_PLUS_FLAGS", "BL"),
    ("INSUNITS", "BS"),
    ("CEPSNTYPE", "BS"),
    ("?CEPSNTYPE3", None),
    ("CPSNID", "H"),
    ("FINGERPRINTGUID", "TV"),
    ("VERSIONGUID", "TV"),
    ("PAPER_SPACE_BLOCK_RECORD", "H"),
    ("MODEL_SPACE_BLOCK_RECORD", "H"),
    ("BYLAYER_LTYPE", "H"),
    ("BYBLOCK_LTYPE", "H"),
    ("CONTINUOUS_LTYPE", "H"),
    ("UNKNOWN", "BS"),
    ("UNKNOWN", "BS"),
    ("UNKNOWN", "BS"),
    ("UNKNOWN", "BS"),
]


class Dwg:
    def __init__(self, datos):
        self.d = datos
        self.errores = []
        self.avisos = []
        self.hv = {}
        self.clases = {}
        self.mapa = {}
        self.objetos = {}

    def error(self, m):
        self.errores.append(m)

    # ---------- encabezado de archivo ----------
    def archivo(self):
        d = self.d
        if d[:6] != b"AC1015":
            raise ErrorDwg(f"versión {d[:6]!r}, se esperaba AC1015")
        if d[6:11] != b"\0\0\0\0\0":
            self.error("bytes 6-10 no son cero")
        self.mant = d[11]
        self.byte12 = d[12]
        self.preview = struct.unpack_from("<I", d, 13)[0]
        self.ver_app = d[17]
        self.mant_app = d[18]
        self.codepage = struct.unpack_from("<H", d, 19)[0]
        n = struct.unpack_from("<I", d, 21)[0]
        i = 25
        self.secciones = {}
        for _ in range(n):
            num, dir_, tam = struct.unpack_from("<BII", d, i)
            i += 9
            self.secciones[num] = (dir_, tam)
        crc = struct.unpack_from("<H", d, i)[0]
        esperado = crc16(d[:i], 0) ^ MAGIA_SECCIONES.get(n, 0)
        if crc != esperado:
            self.error(f"CRC del encabezado de archivo {crc:04x} != {esperado:04x}")
        if d[i + 2:i + 18] != CENT_ARCH_FIN:
            self.error("centinela final del encabezado de archivo")
        self.fin_encabezado = i + 18

    # ---------- variables de encabezado ----------
    def variables(self):
        dir_, tam = self.secciones[0]
        s = self.d[dir_:dir_ + tam]
        if s[:16] != CENT_HDR_INI:
            self.error("centinela inicial de variables")
        n = struct.unpack_from("<I", s, 16)[0]
        if 16 + 4 + n + 2 + 16 != tam:
            self.error(f"tamaño de variables {n} no cuadra con la sección {tam}")
        crc = struct.unpack_from("<H", s, 20 + n)[0]
        if crc != crc16(s[16:20 + n], 0xC0C1):
            self.error("CRC de variables")
        if s[22 + n:38 + n] != CENT_HDR_FIN:
            self.error("centinela final de variables")
        b = Bits(s, 20 * 8, (20 + n) * 8)
        hv = {}
        saltar = False
        for nombre, tipo in VARS_R2000:
            if nombre == "?CEPSNTYPE3":
                saltar = hv.get("CEPSNTYPE") != 3
                continue
            if saltar:
                saltar = False
                continue
            v = self.leer_tipo(b, tipo)
            if nombre in hv and nombre != "UNKNOWN":
                nombre = nombre + "_2"
            hv[nombre] = v
        sobra = b.fin - b.p
        if sobra >= 8:
            self.error(f"variables: sobran {sobra} bits")
        self.hv = hv

    @staticmethod
    def leer_tipo(b, tipo):
        return {
            "B": b.b, "BS": b.bs, "BL": b.bl, "BD": b.bd, "RC": b.rc, "TV": b.t, "T": b.t,
            "H": b.h, "CMC": b.cmc, "3BD": b.bd3, "2RD": b.rd2,
        }[tipo]()

    # ---------- clases ----------
    def leer_clases(self):
        dir_, tam = self.secciones[1]
        s = self.d[dir_:dir_ + tam]
        if s[:16] != CENT_CLS_INI:
            self.error("centinela inicial de clases")
        n = struct.unpack_from("<I", s, 16)[0]
        if 16 + 4 + n + 2 + 16 != tam:
            self.error(f"tamaño de clases {n} no cuadra con la sección {tam}")
        crc = struct.unpack_from("<H", s, 20 + n)[0]
        if crc != crc16(s[16:20 + n], 0xC0C1):
            self.error("CRC de clases")
        if s[22 + n:38 + n] != CENT_CLS_FIN:
            self.error("centinela final de clases")
        b = Bits(s, 20 * 8, (20 + n) * 8)
        while b.fin - b.p >= 8:
            num = b.bs()
            ver = b.bs()
            app = b.t()
            cpp = b.t()
            nom = b.t()
            proxy = b.b()
            ent = b.bs()
            self.clases[num] = dict(ver=ver, app=app, cpp=cpp, nombre=nom, proxy=proxy, item=ent)

    # ---------- mapa de objetos ----------
    def leer_mapa(self):
        dir_, tam = self.secciones[2]
        d = self.d
        p = dir_
        h = 0
        loc = 0
        while True:
            n = (d[p] << 8) | d[p + 1]
            fin = p + n
            crc = (d[fin] << 8) | d[fin + 1]
            if crc != crc16(d[p:fin], 0xC0C1):
                self.error(f"CRC del mapa de objetos en {p}")
            if n == 2:
                p = fin + 2
                break
            if n > 2040:
                self.error(f"bloque del mapa de {n} bytes (máx 2040)")
            q = p + 2
            h = 0
            loc = 0
            while q < fin:
                dh, q = mc(d, q, con_signo=False)
                dl, q = mc(d, q, con_signo=True)
                h += dh
                loc += dl
                if h in self.mapa:
                    self.error(f"handle {h:X} repetido en el mapa")
                self.mapa[h] = loc
            if q != fin:
                self.error("bloque del mapa mal cerrado")
            p = fin + 2
        if p != dir_ + tam:
            self.error(f"el mapa termina en {p} y la sección en {dir_ + tam}")

    # ---------- objetos ----------
    def leer_objetos(self):
        d = self.d
        for h, loc in sorted(self.mapa.items()):
            try:
                tam, q = ms(d, loc)
                datos = d[q:q + tam]
                crc = struct.unpack_from("<H", d, q + tam)[0]
                if crc != crc16(d[loc:q + tam], 0xC0C1):
                    self.error(f"CRC del objeto {h:X}")
                b = Bits(datos)
                tipo = b.bs()
                bitsize = b.rl()
                code, hh = b.h()
                if hh != h:
                    self.error(f"objeto en el mapa como {h:X} dice ser {hh:X}")
                eed = []
                while True:
                    n = b.bs()
                    if n == 0:
                        break
                    app = b.h()
                    eed.append((app, b.bytes_(n)))
                o = dict(h=h, tipo=tipo, nombre=self.nombre_tipo(tipo), tam=tam, bitsize=bitsize,
                         eed=eed, datos=datos, inicio=b.p)
                self.objetos[h] = o
                if bitsize > tam * 8:
                    self.error(f"{h:X}: bitsize {bitsize} > {tam * 8}")
            except (ErrorDwg, IndexError, struct.error) as e:
                self.error(f"objeto {h:X} ilegible: {e}")

    def nombre_tipo(self, t):
        if t in TIPOS:
            return TIPOS[t]
        c = self.clases.get(t)
        return c["nombre"] if c else f"?{t}"

    def es_entidad(self, t):
        if t in TIPOS:
            return t in ENTIDADES
        c = self.clases.get(t)
        return bool(c and c["item"] == 0x1F2)

    # ---------- contenido de cada objeto ----------
    def detallar(self):
        for h, o in self.objetos.items():
            try:
                self.detallar_uno(o)
            except (ErrorDwg, IndexError, struct.error, UnicodeDecodeError) as e:
                self.error(f"{h:X} {o['nombre']}: {e}")

    def detallar_uno(self, o):
        b = Bits(o["datos"], o["inicio"], o["bitsize"])
        hs = Bits(o["datos"], o["bitsize"], o["tam"] * 8)
        f = {}
        o["f"] = f
        nombre = o["nombre"]
        ent = self.es_entidad(o["tipo"])
        o["entidad"] = ent
        if ent:
            if b.b():
                n = b.rl()
                b.bytes_(n)
            f["entmode"] = b.bb()
            nreac = b.bl()
            f["nolinks"] = b.b()
            f["color"] = b.cmc()
            f["ltscale"] = b.bd()
            f["ltflags"] = b.bb()
            f["psflags"] = b.bb()
            f["invisible"] = b.bs()
            f["linewt"] = b.rc()
        else:
            nreac = b.bl()
        lector = getattr(self, "d_" + nombre, None)
        hd = {}
        o["hd"] = hd
        if ent:
            if f["entmode"] == 0:
                hd["owner"] = hs.h()
        else:
            hd["owner"] = hs.h()
        hd["reactors"] = [hs.h() for _ in range(nreac)]
        hd["xdic"] = hs.h()
        if ent:
            if not f["nolinks"]:
                hd["prev"] = hs.h()
                hd["next"] = hs.h()
            hd["layer"] = hs.h()
            if f["ltflags"] == 3:
                hd["ltype"] = hs.h()
            if f["psflags"] == 3:
                hd["plotstyle"] = hs.h()
        if lector is None:
            o["sin_detalle"] = True
            return
        lector(b, hs, f, hd)
        sobra = b.fin - b.p
        if sobra != 0:
            self.error(f"{o['h']:X} {nombre}: los datos terminan a {sobra} bits del tamaño declarado")
        sobra_h = hs.fin - hs.p
        if sobra_h >= 8 or sobra_h < 0:
            self.error(f"{o['h']:X} {nombre}: sobran {sobra_h} bits de handles")

    # --- tablas ---
    def tabla(self, b, hs, f, hd):
        f["name"] = b.t()
        f["xref_ref"] = b.b()
        f["xref_res"] = b.bs()
        f["xref_dep"] = b.b()
        hd["xref"] = hs.h()

    def control(self, b, hs, f, hd):
        f["n"] = b.bs()
        hd["entries"] = [hs.h() for _ in range(f["n"])]

    def d_BLOCK_CONTROL(self, b, hs, f, hd):
        self.control(b, hs, f, hd)
        hd["mspace"] = hs.h()
        hd["pspace"] = hs.h()

    d_LAYER_CONTROL = d_STYLE_CONTROL = d_VIEW_CONTROL = d_UCS_CONTROL = control
    d_VPORT_CONTROL = d_APPID_CONTROL = d_VX_CONTROL = control

    def d_LTYPE_CONTROL(self, b, hs, f, hd):
        self.control(b, hs, f, hd)
        hd["byblock"] = hs.h()
        hd["bylayer"] = hs.h()

    def d_DIMSTYLE_CONTROL(self, b, hs, f, hd):
        f["n"] = b.bs()
        f["nmas"] = b.rc()
        hd["entries"] = [hs.h() for _ in range(f["n"])]
        hd["mas"] = [hs.h() for _ in range(f["nmas"])]

    def d_BLOCK_HEADER(self, b, hs, f, hd):
        self.tabla(b, hs, f, hd)
        f["anon"] = b.b()
        f["attrs"] = b.b()
        f["xref"] = b.b()
        f["overlay"] = b.b()
        f["loaded"] = b.b()
        f["base"] = b.bd3()
        f["xref_path"] = b.t()
        n = 0
        while True:
            c = b.rc()
            if c == 0:
                break
            if c != 1:
                raise ErrorDwg("lista de inserciones mal formada")
            n += 1
        f["ninserts"] = n
        f["desc"] = b.t()
        np_ = b.bl()
        f["preview"] = len(b.bytes_(np_))
        hd["block"] = hs.h()
        if not f["xref"] and not f["overlay"]:
            hd["first"] = hs.h()
            hd["last"] = hs.h()
        hd["endblk"] = hs.h()
        hd["inserts"] = [hs.h() for _ in range(n)]
        hd["layout"] = hs.h()

    def d_LAYER(self, b, hs, f, hd):
        self.tabla(b, hs, f, hd)
        f["flag0"] = b.bs()
        f["color"] = b.cmc()
        hd["plotstyle"] = hs.h()
        hd["ltype"] = hs.h()

    def d_STYLE(self, b, hs, f, hd):
        self.tabla(b, hs, f, hd)
        f["shape"] = b.b()
        f["vertical"] = b.b()
        f["size"] = b.bd()
        f["width"] = b.bd()
        f["oblique"] = b.bd()
        f["gen"] = b.rc()
        f["last_h"] = b.bd()
        f["font"] = b.t()
        f["bigfont"] = b.t()

    def d_LTYPE(self, b, hs, f, hd):
        self.tabla(b, hs, f, hd)
        f["desc"] = b.t()
        f["len"] = b.bd()
        f["align"] = b.rc()
        f["ndash"] = b.rc()
        dashes = []
        for _ in range(f["ndash"]):
            dashes.append((b.bd(), b.bs(), b.rd(), b.rd(), b.bd(), b.bd(), b.bs()))
            hd.setdefault("dash_style", []).append(hs.h())
        f["dashes"] = dashes
        f["strings"] = b.bytes_(256)

    def d_APPID(self, b, hs, f, hd):
        self.tabla(b, hs, f, hd)
        f["unknown"] = b.rc()

    def d_VPORT(self, b, hs, f, hd):
        self.tabla(b, hs, f, hd)
        for k in ("viewsize", "viewwidth"):
            f[k] = b.bd()
        f["ctr"] = b.rd2()
        f["target"] = b.bd3()
        f["dir"] = b.bd3()
        for k in ("twist", "lens", "front", "back"):
            f[k] = b.bd()
        f["viewmode"] = b.bits(4)
        f["render"] = b.rc()
        f["ll"] = b.rd2()
        f["ur"] = b.rd2()
        f["ucsfollow"] = b.b()
        f["circlezoom"] = b.bs()
        f["fastzoom"] = b.b()
        f["ucsicon"] = b.bb()
        f["grid"] = b.b()
        f["gridunit"] = b.rd2()
        f["snap"] = b.b()
        f["snapstyle"] = b.b()
        f["snapiso"] = b.bs()
        f["snapang"] = b.bd()
        f["snapbase"] = b.rd2()
        f["snapunit"] = b.rd2()
        f["ucs_at_origin"] = b.b()
        f["ucsvp"] = b.b()
        f["ucsorg"] = b.bd3()
        f["ucsx"] = b.bd3()
        f["ucsy"] = b.bd3()
        f["elev"] = b.bd()
        f["ortho"] = b.bs()
        hd["named_ucs"] = hs.h()
        hd["base_ucs"] = hs.h()

    DIMSTYLE_CAMPOS = (
        "T:DIMPOST T:DIMAPOST BD:DIMSCALE BD:DIMASZ BD:DIMEXO BD:DIMDLI BD:DIMEXE BD:DIMRND "
        "BD:DIMDLE BD:DIMTP BD:DIMTM B:DIMTOL B:DIMLIM B:DIMTIH B:DIMTOH B:DIMSE1 B:DIMSE2 "
        "BS:DIMTAD BS:DIMZIN BS:DIMAZIN BD:DIMTXT BD:DIMCEN BD:DIMTSZ BD:DIMALTF BD:DIMLFAC "
        "BD:DIMTVP BD:DIMTFAC BD:DIMGAP BD:DIMALTRND B:DIMALT BS:DIMALTD B:DIMTOFL B:DIMSAH "
        "B:DIMTIX B:DIMSOXD CMC:DIMCLRD CMC:DIMCLRE CMC:DIMCLRT BS:DIMADEC BS:DIMDEC "
        "BS:DIMTDEC BS:DIMALTU BS:DIMALTTD BS:DIMAUNIT BS:DIMFRAC BS:DIMLUNIT BS:DIMDSEP "
        "BS:DIMTMOVE BS:DIMJUST B:DIMSD1 B:DIMSD2 BS:DIMTOLJ BS:DIMTZIN BS:DIMALTZ BS:DIMALTTZ "
        "B:DIMUPT BS:DIMATFIT BS:DIMLWD BS:DIMLWE B:flag0").split()

    def d_DIMSTYLE(self, b, hs, f, hd):
        self.tabla(b, hs, f, hd)
        for c in self.DIMSTYLE_CAMPOS:
            t, n = c.split(":")
            f[n] = self.leer_tipo(b, t)
        for k in ("DIMTXSTY", "DIMLDRBLK", "DIMBLK", "DIMBLK1", "DIMBLK2"):
            hd[k] = hs.h()

    # --- objetos ---
    def d_DICTIONARY(self, b, hs, f, hd):
        n = b.bl()
        f["cloning"] = b.bs()
        f["hard"] = b.rc()
        f["nombres"] = [b.t() for _ in range(n)]
        hd["items"] = [hs.h() for _ in range(n)]

    def d_ACDBDICTIONARYWDFLT(self, b, hs, f, hd):
        self.d_DICTIONARY(b, hs, f, hd)
        hd["default"] = hs.h()

    def d_ACDBPLACEHOLDER(self, b, hs, f, hd):
        pass

    def d_DICTIONARYVAR(self, b, hs, f, hd):
        f["schema"] = b.rc()
        f["valor"] = b.t()

    def d_MLINESTYLE(self, b, hs, f, hd):
        f["name"] = b.t()
        f["desc"] = b.t()
        f["flag"] = b.bs()
        f["fill"] = b.cmc()
        f["a0"] = b.bd()
        f["a1"] = b.bd()
        n = b.rc()
        f["lineas"] = [(b.bd(), b.cmc(), b.bss()) for _ in range(n)]

    def d_XRECORD(self, b, hs, f, hd):
        n = b.bl()
        f["datos"] = b.bytes_(n)
        f["cloning"] = b.bs()
        hd["objs"] = []
        while hs.fin - hs.p >= 8:
            hd["objs"].append(hs.h())

    def d_LAYOUT(self, b, hs, f, hd):
        f["printer"] = b.t()
        f["paper"] = b.t()
        f["plot_flags"] = b.bs()
        f["margins"] = (b.bd(), b.bd(), b.bd(), b.bd())
        f["paper_wh"] = (b.bd(), b.bd())
        f["media"] = b.t()
        f["origin"] = b.bd2()
        f["paper_unit"] = b.bs()
        f["rotation"] = b.bs()
        f["plot_type"] = b.bs()
        f["win_ll"] = b.bd2()
        f["win_ur"] = b.bd2()
        f["view"] = b.t()
        f["paper_units"] = b.bd()
        f["drawing_units"] = b.bd()
        f["stylesheet"] = b.t()
        f["scale_type"] = b.bs()
        f["scale"] = b.bd()
        f["img_origin"] = b.bd2()
        f["name"] = b.t()
        f["tab"] = b.bs()
        f["flags"] = b.bs()
        f["insbase"] = b.bd3()
        f["limmin"] = b.rd2()
        f["limmax"] = b.rd2()
        f["ucsorg"] = b.bd3()
        f["ucsx"] = b.bd3()
        f["ucsy"] = b.bd3()
        f["elev"] = b.bd()
        f["ortho"] = b.bs()
        f["extmin"] = b.bd3()
        f["extmax"] = b.bd3()
        hd["block"] = hs.h()
        hd["viewport"] = hs.h()
        hd["base_ucs"] = hs.h()
        hd["named_ucs"] = hs.h()

    # --- entidades ---
    def d_BLOCK(self, b, hs, f, hd):
        f["name"] = b.t()

    def d_ENDBLK(self, b, hs, f, hd):
        pass

    def d_SEQEND(self, b, hs, f, hd):
        pass

    def d_LINE(self, b, hs, f, hd):
        z0 = b.b()
        sx = b.rd()
        ex = b.dd(sx)
        sy = b.rd()
        ey = b.dd(sy)
        sz = ez = 0.0
        if not z0:
            sz = b.rd()
            ez = b.dd(sz)
        f["a"] = (sx, sy, sz)
        f["b"] = (ex, ey, ez)
        f["thick"] = b.bt()
        f["extr"] = b.be()

    def d_CIRCLE(self, b, hs, f, hd):
        f["c"] = b.bd3()
        f["r"] = b.bd()
        f["thick"] = b.bt()
        f["extr"] = b.be()

    def d_TEXT(self, b, hs, f, hd):
        fl = b.rc()
        f["elev"] = 0.0 if fl & 1 else b.rd()
        f["ins"] = b.rd2()
        if not fl & 2:
            f["align"] = (b.dd(f["ins"][0]), b.dd(f["ins"][1]))
        f["extr"] = b.be()
        f["thick"] = b.bt()
        f["oblique"] = 0.0 if fl & 4 else b.rd()
        f["rot"] = 0.0 if fl & 8 else b.rd()
        f["height"] = b.rd()
        f["width"] = 1.0 if fl & 16 else b.rd()
        f["text"] = b.t()
        f["gen"] = 0 if fl & 32 else b.bs()
        f["halign"] = 0 if fl & 64 else b.bs()
        f["valign"] = 0 if fl & 128 else b.bs()
        hd["style"] = hs.h()

    def d_LWPOLYLINE(self, b, hs, f, hd):
        fl = b.bs()
        f["flag"] = fl
        if fl & 4:
            f["cwidth"] = b.bd()
        if fl & 8:
            f["elev"] = b.bd()
        if fl & 2:
            f["thick"] = b.bd()
        if fl & 1:
            f["extr"] = b.bd3()
        n = b.bl()
        nb = b.bl() if fl & 16 else 0
        nw = b.bl() if fl & 32 else 0
        pts = []
        for i in range(n):
            if i == 0:
                pts.append(b.rd2())
            else:
                pts.append((b.dd(pts[-1][0]), b.dd(pts[-1][1])))
        f["pts"] = pts
        f["bulges"] = [b.bd() for _ in range(nb)]
        f["widths"] = [(b.bd(), b.bd()) for _ in range(nw)]

    def dim_comun(self, b, f):
        f["extr"] = b.bd3()
        f["textmid"] = b.rd2()
        f["elev"] = b.bd()
        f["flag1"] = b.rc()
        f["user_text"] = b.t()
        f["text_rot"] = b.bd()
        f["horiz_dir"] = b.bd()
        f["ins_scale"] = b.bd3()
        f["ins_rot"] = b.bd()
        f["attach"] = b.bs()
        f["lspace_style"] = b.bs()
        f["lspace_factor"] = b.bd()
        f["measure"] = b.bd()
        f["clone_ins"] = b.rd2()

    def d_DIMENSION_ALIGNED(self, b, hs, f, hd):
        self.dim_comun(b, f)
        f["x1"] = b.bd3()
        f["x2"] = b.bd3()
        f["def"] = b.bd3()
        f["oblique"] = b.bd()
        hd["dimstyle"] = hs.h()
        hd["block"] = hs.h()

    def d_DIMENSION_LINEAR(self, b, hs, f, hd):
        self.dim_comun(b, f)
        f["x1"] = b.bd3()
        f["x2"] = b.bd3()
        f["def"] = b.bd3()
        f["oblique"] = b.bd()
        f["rot"] = b.bd()
        hd["dimstyle"] = hs.h()
        hd["block"] = hs.h()

    # ---------- coherencia entre objetos (lo que AutoCAD enlaza al abrir) ----------
    def abs_(self, ref, desde):
        code, v = ref
        if code in (0, 2, 3, 4, 5):
            return v
        if code == 6:
            return desde + 1
        if code == 8:
            return desde - 1
        if code == 10:
            return desde + v
        if code == 12:
            return desde - v
        self.error(f"código de handle {code} desconocido en {desde:X}")
        return 0

    def tipo_de(self, h):
        o = self.objetos.get(h)
        return o["nombre"] if o else None

    def debe(self, desde, campo, ref, tipos, nulo=False):
        h = self.abs_(ref, desde) if isinstance(ref, tuple) else ref
        if h == 0:
            if not nulo:
                self.error(f"{desde:X}: {campo} es nulo")
            return 0
        t = self.tipo_de(h)
        if t is None:
            self.error(f"{desde:X}: {campo} apunta a {h:X}, que no existe")
        elif tipos and t not in tipos:
            self.error(f"{desde:X}: {campo} apunta a {h:X} ({t}), se esperaba {'/'.join(tipos)}")
        return h

    def verificar(self):
        hv = self.hv
        maximo = max(self.objetos) if self.objetos else 0
        if hv["HANDSEED"][1] <= maximo:
            self.error(f"HANDSEED {hv['HANDSEED'][1]:X} no es mayor que el último handle {maximo:X}")
        esperado = {
            "CLAYER": ["LAYER"], "TEXTSTYLE": ["STYLE"], "CELTYPE": ["LTYPE"], "DIMSTYLE": ["DIMSTYLE"],
            "CMLSTYLE": ["MLINESTYLE"], "DIMTXSTY": ["STYLE"], "BLOCK_CONTROL_OBJECT": ["BLOCK_CONTROL"],
            "LAYER_CONTROL_OBJECT": ["LAYER_CONTROL"], "STYLE_CONTROL_OBJECT": ["STYLE_CONTROL"],
            "LINETYPE_CONTROL_OBJECT": ["LTYPE_CONTROL"], "VIEW_CONTROL_OBJECT": ["VIEW_CONTROL"],
            "UCS_CONTROL_OBJECT": ["UCS_CONTROL"], "VPORT_CONTROL_OBJECT": ["VPORT_CONTROL"],
            "APPID_CONTROL_OBJECT": ["APPID_CONTROL"], "DIMSTYLE_CONTROL_OBJECT": ["DIMSTYLE_CONTROL"],
            "VIEWPORT_ENTITY_HEADER_CONTROL_OBJECT": ["VX_CONTROL"], "ACAD_GROUP_DICTIONARY": ["DICTIONARY"],
            "ACAD_MLINESTYLE_DICTIONARY": ["DICTIONARY"], "ROOT_DICTIONARY": ["DICTIONARY"],
            "LAYOUTS_DICTIONARY": ["DICTIONARY"], "PLOTSETTINGS_DICTIONARY": ["DICTIONARY"],
            "PLOTSTYLES_DICTIONARY": ["ACDBDICTIONARYWDFLT"], "PAPER_SPACE_BLOCK_RECORD": ["BLOCK_HEADER"],
            "MODEL_SPACE_BLOCK_RECORD": ["BLOCK_HEADER"], "BYLAYER_LTYPE": ["LTYPE"], "BYBLOCK_LTYPE": ["LTYPE"],
            "CONTINUOUS_LTYPE": ["LTYPE"],
        }
        for k, tipos in esperado.items():
            self.debe(0, "$" + k, hv[k][1], tipos)
        ms = hv["MODEL_SPACE_BLOCK_RECORD"][1]
        ps = hv["PAPER_SPACE_BLOCK_RECORD"][1]
        for h, o in self.objetos.items():
            if "owner" in o.get("hd", {}):
                dueno = self.abs_(o["hd"]["owner"], h)
                if dueno and dueno not in self.objetos:
                    self.error(f"{h:X} {o['nombre']}: el dueño {dueno:X} no existe")
                o["dueno"] = dueno
        for h, o in self.objetos.items():
            if "hd" not in o or o.get("sin_detalle"):
                continue
            hd, f, n = o["hd"], o["f"], o["nombre"]
            for r in hd.get("reactors", []):
                self.debe(h, "reactor", r, None)
            if hd.get("xdic") and self.abs_(hd["xdic"], h):
                self.debe(h, "xdic", hd["xdic"], ["DICTIONARY"])
            if n.endswith("_CONTROL"):
                for e in hd["entries"]:
                    eh = self.debe(h, "entrada", e, None, nulo=True)
                    if eh and self.objetos.get(eh, {}).get("dueno") not in (None, h):
                        pass
            if o["entidad"]:
                self.debe(h, "capa", hd["layer"], ["LAYER"])
                if f["ltflags"] == 3:
                    self.debe(h, "tipo de línea", hd["ltype"], ["LTYPE"])
            if n == "BLOCK_HEADER":
                self.debe(h, "BLOCK", hd["block"], ["BLOCK"])
                self.debe(h, "ENDBLK", hd["endblk"], ["ENDBLK"])
                if hd.get("layout") and self.abs_(hd["layout"], h):
                    lay = self.debe(h, "layout", hd["layout"], ["LAYOUT"])
                    if lay in self.objetos and self.abs_(self.objetos[lay]["hd"]["block"], lay) != h:
                        self.error(f"{h:X}: su LAYOUT {lay:X} apunta a otro bloque")
                prim = self.abs_(hd.get("first", (0, 0)), h)
                ult = self.abs_(hd.get("last", (0, 0)), h)
                if (prim == 0) != (ult == 0):
                    self.error(f"{h:X}: primera/última entidad incompletas")
                visto = []
                x = prim
                while x:
                    if x in visto or len(visto) > len(self.objetos):
                        self.error(f"{h:X}: cadena de entidades en ciclo")
                        break
                    e = self.objetos.get(x)
                    if not e or not e.get("entidad"):
                        self.error(f"{h:X}: la cadena pasa por {x:X}, que no es entidad")
                        break
                    visto.append(x)
                    modo = e["f"]["entmode"]
                    dueno_e = e.get("dueno") if modo == 0 else (ps if modo == 1 else ms)
                    if dueno_e != h:
                        self.error(f"{x:X}: está en la cadena de {h:X} pero su dueño es {dueno_e}")
                    sig = self.abs_(e["hd"]["next"], x) if not e["f"]["nolinks"] else x + 1
                    if sig:
                        s = self.objetos.get(sig)
                        if s and s.get("entidad"):
                            ant = self.abs_(s["hd"]["prev"], sig) if not s["f"]["nolinks"] else sig - 1
                            if ant != x:
                                self.error(f"{sig:X}: su anterior es {ant:X} y no {x:X}")
                    if x == ult:
                        break
                    x = sig
                if prim and (not visto or visto[-1] != ult):
                    self.error(f"{h:X}: la cadena no llega a la última entidad {ult:X}")
                o["cadena"] = visto
            if n in ("BLOCK", "ENDBLK"):
                pass
            if n == "TEXT":
                self.debe(h, "estilo", hd["style"], ["STYLE"])
            if n in ("DIMENSION_ALIGNED", "DIMENSION_LINEAR"):
                self.debe(h, "estilo de cota", hd["dimstyle"], ["DIMSTYLE"])
                bh = self.debe(h, "bloque de cota", hd["block"], ["BLOCK_HEADER"])
                if bh in self.objetos and not self.objetos[bh]["f"].get("anon"):
                    self.error(f"{h:X}: el bloque de la cota no es anónimo")
            if n == "LAYER":
                self.debe(h, "tipo de línea", hd["ltype"], ["LTYPE"])
            if n in ("DICTIONARY", "ACDBDICTIONARYWDFLT"):
                if len(f["nombres"]) != len(hd["items"]):
                    self.error(f"{h:X}: nombres e items no cuadran")
                for nom, it in zip(f["nombres"], hd["items"]):
                    ih = self.debe(h, f"item {nom}", it, None, nulo=True)
                    if ih in self.objetos and self.objetos[ih].get("dueno") not in (h, None):
                        self.avisos.append(f"{ih:X} ({nom}) está en el diccionario {h:X} pero su dueño es {self.objetos[ih].get('dueno'):X}")
            if n == "LAYOUT":
                self.debe(h, "bloque", hd["block"], ["BLOCK_HEADER"])
        # los BLOCK/ENDBLK de cada bloque pertenecen a su cabecera
        for h, o in self.objetos.items():
            if o["nombre"] == "BLOCK_HEADER" and "hd" in o:
                for campo in ("block", "endblk"):
                    x = self.abs_(o["hd"][campo], h)
                    e = self.objetos.get(x)
                    if e and "f" in e:
                        modo = e["f"]["entmode"]
                        d = e.get("dueno") if modo == 0 else (ps if modo == 1 else ms)
                        if d != h:
                            self.error(f"{x:X} {campo.upper()} de {h:X} tiene dueño {d}")

    def leer(self):
        self.archivo()
        self.variables()
        self.leer_clases()
        self.leer_mapa()
        self.leer_objetos()
        self.detallar()
        self.verificar()
        return self


def main():
    import argparse
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("archivos", nargs="+")
    ap.add_argument("--volcar", action="store_true", help="imprime cada objeto")
    a = ap.parse_args()
    malos = 0
    for ruta in a.archivos:
        w = Dwg(open(ruta, "rb").read())
        try:
            w.leer()
        except (ErrorDwg, IndexError, struct.error, KeyError) as e:
            w.error(f"no se pudo leer: {e!r}")
        if a.volcar:
            for h, o in sorted(w.objetos.items()):
                print(f"{h:X} {o['nombre']} {o.get('f', {})} {o.get('hd', {})}")
        estado = "OK" if not w.errores else f"{len(w.errores)} errores"
        print(f"{ruta}: {estado}, {len(w.objetos)} objetos")
        for e in w.errores[:40]:
            print("   ", e)
        malos += bool(w.errores)
    sys.exit(1 if malos else 0)


if __name__ == "__main__":
    main()
