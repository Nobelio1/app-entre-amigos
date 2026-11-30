#!/usr/bin/env python3
import random
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

CARPETA = Path(__file__).resolve().parent / "boletas"
FUENTES = [
    "/usr/share/fonts/liberation-mono-fonts/LiberationMono-Regular.ttf",
    "/usr/share/fonts/truetype/liberation/LiberationMono-Regular.ttf",
    "/usr/share/fonts/dejavu-sans-mono-fonts/DejaVuSansMono.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf",
    "/Library/Fonts/Courier New.ttf",
    "C:/Windows/Fonts/cour.ttf",
]

BOLETAS = [
    {
        "archivo": "01-polleria.jpg",
        "comercio": "POLLERIA EL BUEN SABOR S.A.C.",
        "direccion": "Av. Los Jazmines 482 - Lima",
        "serie": "B001-00004127",
        "fecha": "28/11/2026 21:14",
        "items": [("1/2 Pollo a la brasa", 1, "38.90"), ("1/4 Pollo a la brasa", 2, "22.50"),
                  ("Chicha morada 1L", 1, "12.00"), ("Ensalada familiar", 1, "9.50")],
        "servicio": None,
    },
    {
        "archivo": "02-grifo.jpg",
        "comercio": "ESTACION DE SERVICIOS LOS ANDES E.I.R.L.",
        "direccion": "Carretera Central Km 23.5 - Chaclacayo",
        "serie": "B014-00031876",
        "fecha": "27/11/2026 07:42",
        "items": [("Gasohol 90 (gal)", 8, "15.00")],
        "servicio": None,
    },
    {
        "archivo": "03-cine.jpg",
        "comercio": "CINEMAS DEL SOL S.A.",
        "direccion": "C.C. Plaza Norte Local 210 - Independencia",
        "serie": "B007-00120554",
        "fecha": "26/11/2026 19:05",
        "items": [("Entrada 2D General", 3, "18.00"), ("Combo duo cancha+gaseosa", 1, "32.00"),
                  ("Agua mineral 625ml", 1, "6.50")],
        "servicio": None,
    },
    {
        "archivo": "04-hospedaje.jpg",
        "comercio": "HOSPEDAJE MIRADOR DEL VALLE",
        "direccion": "Jr. Bolognesi 155 - Huaraz",
        "serie": "B002-00000893",
        "fecha": "25/11/2026 11:30",
        "items": [("Hab. triple x noche", 2, "135.00"), ("Desayuno adicional", 1, "15.00")],
        "servicio": None,
    },
]

ANCHO = 42  # caracteres por línea del ticket

def fuente(tamano):
    for ruta in FUENTES:
        if Path(ruta).exists():
            return ImageFont.truetype(ruta, tamano)
    return ImageFont.load_default()

def dinero(valor):
    return Decimal(valor).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)

def lineas_ticket(b):
    centrar = lambda t: t.center(ANCHO)
    separador = "-" * ANCHO
    total = sum(dinero(p) * c for _, c, p in b["items"])
    gravada = dinero(total / Decimal("1.18"))
    igv = total - gravada
    lineas = [centrar(b["comercio"][:ANCHO]), centrar("RUC 20" + "".join(random.choice("0123456789") for _ in range(9))),
              centrar(b["direccion"][:ANCHO]), "", centrar("BOLETA DE VENTA ELECTRONICA"), centrar(b["serie"]), "",
              f"Fecha: {b['fecha']}", "Cliente: CLIENTES VARIOS", separador,
              f"{'Cant Descripcion':<30}{'Importe':>12}", separador]
    for nombre, cant, precio in b["items"]:
        lineas.append(f"{cant:>3}  {nombre[:24]:<24}{dinero(precio) * cant:>13}")
        if cant > 1:
            lineas.append(f"     P.U. {dinero(precio)}")
    lineas += [separador,
               f"{'OP. GRAVADA':<28}S/ {gravada:>11}",
               f"{'IGV 18%':<28}S/ {igv:>11}",
               f"{'TOTAL A PAGAR':<28}S/ {total:>11}", separador,
               "Forma de pago: TARJETA VISA ****4821", "",
               centrar("Representacion impresa de la"), centrar("Boleta de Venta Electronica"), "",
               centrar("Gracias por su preferencia!"), "", centrar("(documento de demostracion)")]
    return lineas, total

def dibujar(b):
    lineas, total = lineas_ticket(b)
    f = fuente(26)
    alto_linea = 34
    margen = 40
    ancho_px = int(f.getlength("M" * ANCHO)) + 2 * margen
    alto_px = alto_linea * len(lineas) + 2 * margen
    papel = Image.new("RGB", (ancho_px, alto_px), (250, 249, 244))
    d = ImageDraw.Draw(papel)
    for i, linea in enumerate(lineas):
        negrita = linea.strip().startswith("TOTAL A PAGAR")
        for dx in ((0, 1) if negrita else (0,)):  # negrita: se dibuja dos veces desplazado 1 px
            d.text((margen + dx, margen + i * alto_linea), linea, font=f, fill=(35, 35, 40))
    papel = papel.filter(ImageFilter.GaussianBlur(0.6))

    fondo = Image.new("RGB", (ancho_px + 260, alto_px + 260), (120, 98, 78))
    ruido = Image.effect_noise(fondo.size, 18).convert("RGB")
    fondo = Image.blend(fondo, ruido, 0.12)
    girado = papel.rotate(random.uniform(-3.5, 3.5), expand=True, fillcolor=(120, 98, 78), resample=Image.BICUBIC)
    fondo.paste(girado, ((fondo.width - girado.width) // 2, (fondo.height - girado.height) // 2))
    return fondo, total

def main():
    random.seed(2026)
    CARPETA.mkdir(parents=True, exist_ok=True)
    for b in BOLETAS:
        imagen, total = dibujar(b)
        destino = CARPETA / b["archivo"]
        imagen.save(destino, "JPEG", quality=88)
        print(f"{destino.name}: total S/ {total}")

if __name__ == "__main__":
    main()
