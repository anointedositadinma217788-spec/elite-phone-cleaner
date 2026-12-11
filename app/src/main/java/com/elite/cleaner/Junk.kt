package com.elite.cleaner

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

data class JunkItem(val uri: Uri,val name: String,val bytes: Long)
data class JunkScan(val items: List<JunkItem>,val truncated: Boolean)
object Junk {
    fun scan(c: Context, tree: Uri): JunkScan {
        val root = DocumentFile.fromTreeUri(c,tree) ?: return JunkScan(emptyList(),false)
        val queue = java.util.ArrayDeque<DocumentFile>(); queue.add(root)
        val found = mutableListOf<JunkItem>(); val seen = mutableSetOf<Uri>(); var count = 0
        while(queue.isNotEmpty() && count < 10000) {
            val file = queue.removeFirst(); if (!seen.add(file.uri)) continue; count++
            if(file.isDirectory) { file.listFiles().forEach { queue.add(it) }; continue }
            val name = file.name ?: continue
            if(file.isFile && CleanPolicy.potentialJunk(name)) found += JunkItem(file.uri,name,file.length())
        }
        return JunkScan(found.sortedByDescending { it.bytes }, queue.isNotEmpty())
    }
    fun remove(c: Context,item:JunkItem): Boolean = runCatching {
        val f = DocumentFile.fromSingleUri(c,item.uri) ?: return@runCatching false
        f.isFile && f.name == item.name && f.length() == item.bytes && CleanPolicy.potentialJunk(item.name) && f.delete()
    }.getOrDefault(false)
}
