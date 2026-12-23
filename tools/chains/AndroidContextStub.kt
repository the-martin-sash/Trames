package android.content
interface AssetManager { fun open(name: String): java.io.InputStream }
abstract class Context { abstract val assets: AssetManager }
