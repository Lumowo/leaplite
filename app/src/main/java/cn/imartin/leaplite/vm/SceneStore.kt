package cn.imartin.leaplite.vm

import cn.imartin.leaplite.data.Repo
import cn.imartin.leaplite.data.Scene
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * 位置场景：新建、删除、开关、改半径与动作，以及后台服务写下的触发记录。
 *
 * 从 MainViewModel 整簇搬出。它只依赖本机场景存储与车况里的坐标，不碰车控通道；
 * 新建场景要读"车辆当前坐标"，所以状态容器也传进来。
 */
internal class SceneStore(
    private val state: MutableStateFlow<Ui>,
    private val repo: Repo,
    private val say: (String) -> Unit,
    private val fail: (String) -> Unit,
    private val op: (String, String, Int, String?) -> Unit
) {

    /** 进「自动化」页时重读触发记录：记录是后台服务写的，界面得重新拿。 */
    fun reloadLogs() {
        state.update { it.copy(sceneLogs = repo.sceneLogs()) }
    }

    fun add(name: String, radius: Int, action: String) {
        val lat = state.value.state?.lat
        val lon = state.value.state?.lon
        if (lat == null || lon == null) {
            fail("车辆还没上报坐标，先刷新一次车况")
            return
        }
        val list = repo.scenes().toMutableList()
        list.add(
            Scene(
                id = System.currentTimeMillis().toString(),
                name = name.ifBlank { "场景 ${list.size + 1}" },
                lat = lat,
                lon = lon,
                radius = radius,
                action = action,
                enabled = true,
                lastInside = true
            )
        )
        repo.saveScenes(list)
        state.update { it.copy(scenes = list) }
        say("场景已创建，进驻 ${radius} 米内触发")
        op("setting", "新建场景 → ${radius} 米内 $action", 1, null)
    }

    fun delete(id: String) {
        val list = repo.scenes().filterNot { it.id == id }
        repo.saveScenes(list)
        state.update { it.copy(scenes = list) }
        say("场景已删除")
        op("setting", "删除场景", 1, id)
    }

    fun toggle(id: String, on: Boolean) {
        val list = repo.scenes().map { if (it.id == id) it.copy(enabled = on) else it }
        val sc = list.firstOrNull { it.id == id }
        repo.saveScenes(list)
        state.update { it.copy(scenes = list) }
        say(
            when {
                sc == null -> "场景开关已改"
                on -> "「${sc.name}」已开，进场 ${sc.radius} 米内生效"
                else -> "「${sc.name}」已关"
            }
        )
        op("setting", "场景「${sc?.name ?: id}」→ " + (if (on) "开启" else "关闭"), 1, null)
    }

    fun update(id: String, action: String, radius: Int) {
        val list = repo.scenes().map {
            if (it.id == id) it.copy(action = action, radius = radius) else it
        }
        repo.saveScenes(list)
        state.update { it.copy(scenes = list) }
        say("场景已保存 · 进场 $radius 米触发")
        op("setting", "场景改为进场 $radius 米 · $action", 1, null)
    }
}
