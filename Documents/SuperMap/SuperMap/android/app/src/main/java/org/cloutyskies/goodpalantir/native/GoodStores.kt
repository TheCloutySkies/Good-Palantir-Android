package org.cloutyskies.goodpalantir.native

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

object HomeStore {
    var data by mutableStateOf(HomeData())
}

object ToolsStore {
    var data by mutableStateOf(ToolsData())
}

object HandoverStore {
    var title by mutableStateOf("HANDOVER.MD")
    var text by mutableStateOf("")
    var blocks by mutableStateOf<List<HandoverBlock>>(emptyList())
}

object SearchStore {
    var query by mutableStateOf("")
    var sections by mutableStateOf<List<SearchSection>>(emptyList())
    var records by mutableStateOf<List<SearchRecord>>(emptyList())
    var places by mutableStateOf<List<SearchPlace>>(emptyList())
    var state by mutableStateOf("idle")
}

/** Raw JSON snapshot stores for the M3 screens that mirror their JS host payloads. */
object NewsStore { var raw by mutableStateOf(JSONObject()) }
object AccountStore { var raw by mutableStateOf(JSONObject()) }
object MessengerStore { var raw by mutableStateOf(JSONObject()) }
object CrimeStore { var raw by mutableStateOf(JSONObject()) }
object BulletinStore { var raw by mutableStateOf(JSONObject()) }
object MapsStore { var data by mutableStateOf(MapsData()) }
object BatmanStore { var raw by mutableStateOf(JSONObject()) }
object ForensicsStore { var raw by mutableStateOf(JSONObject()) }
