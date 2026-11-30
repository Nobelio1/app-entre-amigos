package com.entreamigos.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

object ImagenBoleta {

    private const val LADO_MAXIMO = 1568
    private const val CALIDAD_JPEG = 85

    fun aBase64(context: Context, uri: Uri): String {
        val bitmap = decodificar(context, uri)
        val salida = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, CALIDAD_JPEG, salida)
        bitmap.recycle()
        return Base64.encodeToString(salida.toByteArray(), Base64.NO_WRAP)
    }

    private fun decodificar(context: Context, uri: Uri): Bitmap =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val (ancho, alto) = info.size.width to info.size.height
                val escala = LADO_MAXIMO.toFloat() / max(ancho, alto)
                if (escala < 1f) decoder.setTargetSize((ancho * escala).roundToInt(), (alto * escala).roundToInt())
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, limites) }
            var muestreo = 1
            while (max(limites.outWidth, limites.outHeight) / (muestreo * 2) >= LADO_MAXIMO) muestreo *= 2
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = muestreo })
            } ?: throw java.io.IOException("No se pudo leer la imagen")
        }
}
