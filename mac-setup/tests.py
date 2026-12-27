"""Run the real zsh paths and macOS JSON parser with fake share metadata and no elevation."""
import json, os, pathlib, subprocess, tempfile, unittest

class Setup(unittest.TestCase):
    def setUp(self):
        fixture = tempfile.TemporaryDirectory(prefix="SMB QA a'b ")
        self.addCleanup(fixture.cleanup)
        self.root = pathlib.Path(fixture.name)
        self.inbox = self.root / 'PhoneInbox'
        self.records = self.root / 'records.json'
        self.calls = self.root / 'calls'
        self.records.write_text('{}')
        self.record = dict(path=str(self.inbox),smb_name='PhoneInbox',
                           smb_shared=1,smb_read_only=0,smb_guest_access=0)
        (self.root / 'response').write_text(json.dumps({'PhoneInbox':self.record}))
        src = pathlib.Path(__file__).with_name('setup.zsh').read_text()
        src = src.replace('/usr/sbin/sharing -l -f json', '/bin/cat "$HOME/records.json"')
        src = src.replace('/usr/bin/nc -z -G 1 127.0.0.1 445','/usr/bin/false')
        src = src.replace('/usr/bin/open "$settings"', '/usr/bin/false').replace('</dev/tty','')
        start, end = src.index('publish_folder() {'),src.index('state=$(inspect)')
        src = src[:start]+'''publish_folder() {
          print x >> "$HOME/calls"
          [[ ! -e "$HOME/cancel" ]] || return 1
          /bin/cp "$HOME/response" "$HOME/records.json"
        }
        '''+src[end:]
        assert 'administrator privileges' not in src and '/usr/sbin/sharing' not in src
        self.script=self.root/'fixture.zsh'
        self.script.write_text(src)

    def invoke(self, mode='--assistant', answer='', ok=True):
        res=subprocess.run(['/bin/zsh','-f',self.script,mode],cwd=self.root,
            text=True,capture_output=True,input=answer,env={'HOME':str(self.root), 'LANG':'en_US.UTF-8'})
        self.assertEqual(res.returncode==0,ok,res.stderr+res.stdout)
        return res.stdout.strip()

    def test_first_then_repeat(self):
        self.assertEqual(self.invoke('--status'),'new off')
        self.assertFalse(self.inbox.exists())
        self.assertEqual(self.invoke(),'existing off')
        self.assertEqual(self.inbox.stat().st_mode & 0o777,0o700)
        self.assertEqual(self.invoke(),'existing off')
        self.assertEqual(self.calls.read_text(),'x\n')
    def test_cancel(self):
        self.invoke('--apply','n\n')
        self.assertFalse(self.calls.exists())
        (self.root/'cancel').touch()
        self.invoke(ok=False)
        self.assertFalse(self.inbox.exists())
    def test_cli(self):
        self.invoke('--apply','y\n')
        self.assertTrue(self.inbox.is_dir())
    def test_directory_conflict(self):
        self.inbox.mkdir()
        (self.inbox/'private').write_text('x')
        self.invoke(ok=False)
        self.assertFalse(self.calls.exists())
        self.assertEqual((self.inbox/'private').read_text(),'x')
    def test_symlink(self):
        self.inbox.symlink_to(self.root)
        self.invoke(ok=False)
        self.assertFalse(self.calls.exists())
    def test_fail_closed(self):
        for delta in [dict(smb_guest_access=1),dict(smb_read_only=1),dict(path='/elsewhere'),dict(smb_shared=0)]:
            self.records.write_text(json.dumps({'PhoneInbox':dict(self.record,**delta)}))
            self.invoke(ok=False)
        self.records.write_text('not json')
        self.invoke(ok=False)
        self.assertFalse(self.calls.exists())
if __name__=='__main__':unittest.main()
