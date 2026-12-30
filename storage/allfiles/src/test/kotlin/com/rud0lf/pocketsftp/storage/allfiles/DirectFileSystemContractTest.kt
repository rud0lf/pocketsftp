package com.rud0lf.pocketsftp.storage.allfiles

import com.rud0lf.pocketsftp.core.api.FileSystem
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.testing.FileSystemContractTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.File

class DirectFileSystemContractTest : FileSystemContractTest() {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var rootDir: File

    override fun createFileSystem(): FileSystem {
        rootDir = tempFolder.newFolder("phone-${System.nanoTime()}")
        return DirectFileSystem(rootDir)
    }

    override fun rootOf(fs: FileSystem): NodeRef = NodeRef(fs.id, rootDir.absolutePath)
}
