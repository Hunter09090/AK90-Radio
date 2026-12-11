package com.ak90.radio

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** One-peer Bluetooth Classic RFCOMM transport. Phones must be paired in Android settings first. */
class BluetoothRadioTransport(private val adapter: BluetoothAdapter) {
    companion object {
        private val SERVICE_UUID: UUID = UUID.fromString("d7b4a190-90a0-4f90-a090-90a0a0900090")
        const val FRAME_BYTES = 640
    }

    @Volatile var onFrame: ((ByteArray) -> Unit)? = null
    private val executor = Executors.newCachedThreadPool()
    private val running = AtomicBoolean(false)
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var input: DataInputStream? = null
    @Volatile private var output: DataOutputStream? = null

    fun startHost(onConnected: () -> Unit, onDisconnected: () -> Unit) {
        executor.execute {
            var server: BluetoothServerSocket? = null
            try {
                running.set(true)
                server = adapter.listenUsingRfcommWithServiceRecord("AK90 Radio", SERVICE_UUID)
                val accepted = server.accept()
                server.close()
                socket = accepted
                attachStreams(accepted, onConnected, onDisconnected)
            } catch (_: Exception) {
                running.set(false)
                try { server?.close() } catch (_: Exception) {}
                onDisconnected()
            }
        }
    }

    fun connect(device: BluetoothDevice, onConnected: () -> Unit, onFailed: (String) -> Unit) {
        executor.execute {
            try {
                running.set(true)
                val client = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
                client.connect()
                socket = client
                attachStreams(client, onConnected, { onFailed("Connection closed") })
            } catch (e: Exception) {
                running.set(false)
                onFailed("Could not connect: ${e.message ?: "Bluetooth error"}")
            }
        }
    }

    private fun attachStreams(
        connectedSocket: BluetoothSocket,
        onConnected: () -> Unit,
        onDisconnected: () -> Unit
    ) {
        input = DataInputStream(connectedSocket.inputStream)
        output = DataOutputStream(connectedSocket.outputStream)
        running.set(true)
        onConnected()
        executor.execute {
            val frame = ByteArray(FRAME_BYTES)
            try {
                while (running.get()) {
                    input?.readFully(frame)
                    onFrame?.invoke(frame.copyOf())
                }
            } catch (_: IOException) {
                running.set(false)
                onDisconnected()
            }
        }
    }

    @Synchronized fun sendFrame(frame: ByteArray) {
        if (!running.get()) return
        try {
            val packet = if (frame.size == FRAME_BYTES) frame else frame.copyOf(FRAME_BYTES)
            output?.write(packet)
            output?.flush()
        } catch (_: IOException) {
            running.set(false)
        }
    }

    fun close() {
        running.set(false)
        try { socket?.close() } catch (_: Exception) {}
        try { input?.close() } catch (_: Exception) {}
        try { output?.close() } catch (_: Exception) {}
        executor.shutdownNow()
    }
}