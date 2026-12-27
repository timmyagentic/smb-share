#!/bin/zsh -f
# SMB Share • one-time Mac setup. No network downloads or password collection.
emulate -LR zsh
setopt ERR_EXIT NO_UNSET PIPE_FAIL
export PATH=/usr/bin:/bin:/usr/sbin:/sbin
umask 077
fail() { print -ru2 -- "$1"; exit 1; }
mode=${1:---check}
case "$mode" in
  --check|--status|--apply|--assistant) ;;
  *) fail '用法：/bin/zsh -f setup.zsh --check 或 --apply' ;;
esac
(( EUID != 0 )) || fail '请用普通账户运行，勿用 sudo。'
[[ "$HOME" = /* && -d "$HOME" && -O "$HOME" && ! -L "$HOME" ]] || fail '个人目录异常，请手动设置。'
inbox="$HOME/PhoneInbox"
settings='x-apple.systempreferences:com.apple.Sharing-Settings.extension'

# Only read share metadata, not the contents of any folders. Missing/unknown fields fail closed.
inspect() {
  local listing state
  listing=$(/usr/sbin/sharing -l -f json) || fail '无法读取共享，请手动检查。'
  state=$(print -r -- "$listing" | /usr/bin/osascript -l JavaScript -e '
    ObjC.import("Foundation")
    function run(argv) {
      const input=$.NSFileHandle.fileHandleWithStandardInput.readDataToEndOfFile
      const table=JSON.parse(ObjC.unwrap($.NSString.alloc.initWithDataEncoding(input,$.NSUTF8StringEncoding)))
      if (!table || typeof table !== "object" || Array.isArray(table)) throw Error("Unexpected share list")
      let result="new"
      const path=argv[0]
      for (let key of Object.keys(table)) {
        const entry=table[key]
        if (!entry || typeof entry.path !== "string") throw Error("Unexpected share")
        if (key.toLowerCase() !== "phoneinbox" && String(entry.smb_name).toLowerCase() !== "phoneinbox"
            && entry.path.toLowerCase() !== path.toLowerCase()) continue
        if (result!=="new" || entry.path!==path || entry.smb_name!=="PhoneInbox"
            || entry.smb_shared!==1 || entry.smb_guest_access!==0 || entry.smb_read_only!==0) return "conflict"
        result="existing"
      }
      return result
    }' "$inbox" 2>/dev/null) || fail '无法识别共享，请手动检查。'
  [[ ! -L "$inbox" ]] || fail 'PhoneInbox 是符号链接，请换目录。'
  case "$state" in
    existing)
      [[ -d "$inbox" && -O "$inbox" && -w "$inbox" && -x "$inbox" ]] || fail '无法读写 PhoneInbox，请检查权限。'
      print existing ;;
    new)
      [[ ! -e "$inbox" ]] || fail 'PhoneInbox 已存在，未共享。请手动选空目录。'
      print new ;;
    *) fail '共享冲突。请核对路径、读写和访客权限。' ;;
  esac
}

# System authorization is scoped to adding this one share. Never run a downloaded script as root.
publish_folder() {
  /usr/bin/osascript - "$inbox" <<'APPLESCRIPT'
on run argv
  set folderPath to item 1 of argv
  do shell script "/usr/sbin/sharing -a " & quoted form of folderPath & " -S PhoneInbox -s 001 -g 000 -R 0" with administrator privileges
end run
APPLESCRIPT
}

state=$(inspect) || exit 1
if [[ "$mode" == --apply || "$mode" == --assistant ]] && [[ "$state" == new ]]; then
  if [[ "$mode" == --apply ]]; then
    print -r -- "新建共享  $inbox  ·  可读写，禁用访客"
    print '仅添加此目录，可能需要管理员授权。'
    read -r 'reply?创建并共享？[y/N] ' </dev/tty || exit 1
    [[ "$reply" == [yY] ]] || { print '已取消。'; exit 0; }
  fi
  [[ "$(inspect)" == new ]] || fail '设置已变化，请重新检查。'
  /bin/mkdir -m 700 "$inbox" || fail '文件夹已存在或无法创建，未共享。'
  # Only roll back a freshly created, still-empty directory. Never remove any files.
  if [[ -L "$inbox" || ! -O "$inbox" || "$(/usr/bin/stat -f '%Lp' "$inbox")" != 700 ]] ||
     [[ "$(/bin/ls -lde "$inbox" | /usr/bin/wc -l | /usr/bin/tr -d ' ')" != 1 ]]; then
    /bin/rmdir "$inbox" 2>/dev/null || true
    fail '目录权限异常，未共享。'
  fi
  if ! publish_folder >/dev/null 2>&1; then
    # Recheck before removing the directory in case macOS applied the change despite an error.
    after=$(/usr/sbin/sharing -l -f json) || fail '未能确认共享状态，请检查系统设置。'
    if [[ "$after" != *PhoneInbox* ]]; then /bin/rmdir "$inbox" 2>/dev/null || true; fi
    fail '未授权或共享失败，请检查设置。'
  fi
  state=$(inspect) || exit 1
  [[ "$state" == existing ]] || fail '未能确认共享。请到系统设置核对 PhoneInbox。'
fi

service=off
if /usr/bin/nc -z -G 1 127.0.0.1 445 >/dev/null 2>&1; then service=on; fi
if [[ "$mode" == --status || "$mode" == --assistant ]]; then
  print -r -- "$state $service"
  exit 0
fi
if [[ "$state" == new ]]; then
  print '未创建  ~/PhoneInbox  ·  用 --apply 创建共享'
else
  print '已共享  ~/PhoneInbox  ·  可读写，禁用访客'
fi
if [[ "$service" == off ]]; then
  print '未检测到 SMB。系统设置 → 通用 → 共享 → 文件共享。'
  if [[ "$mode" == --apply ]]; then /usr/bin/open "$settings" || true; fi
fi
print '文件共享 → ⓘ → 选项 → 启用 SMB，勾选账户。'
print -r -- "手机  选 Mac → $(/usr/bin/id -un) → PhoneInbox"
print '停用  从共享列表移除 PhoneInbox，文件保留。'
