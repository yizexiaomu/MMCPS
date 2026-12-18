"""Optional integration: pip install asyncssh. No host config, external machines or permanent keys."""
import asyncio,asyncssh
from play import *

async def main():
 v='160.8'
 with tempfile.TemporaryDirectory(dir=base/'build',prefix='node-',ignore_cleanup_errors=True) as tmp,(base/'build/node-loopback.log').open('w',encoding='utf8') as log:
  root=Path(tmp); remote=root/'mmcps';remote.mkdir()
  hostkey=asyncssh.generate_private_key('ssh-ed25519')
  clientkey=asyncssh.generate_private_key('ssh-ed25519')
  class Server(asyncssh.SSHServer):
   def public_key_auth_supported(self):return True
   def validate_public_key(self,user,key):return user=='tester' and key==clientkey.convert_to_public()
  async def serve(channel):
   # Only the fixed worker entry point is accepted. Never execute incoming shell text.
   cmd=channel.command
   expected='cd mmcps && exec java -Dfile.encoding=UTF-8 -XX:ActiveProcessorCount=2 -XX:+ExitOnOutOfMemoryError -Xms32m -Xmx512m -cp worker.jar:server.jar coopcampaign.WorkerMain --stdio'
   if cmd!=expected:
    print('Invalid SSH command',cmd,file=log);channel.exit(2);return
   args=expected.split('exec java ')[1].split()
   args[args.index('-cp')+1]=os.pathsep.join(('worker.jar','server.jar'))
   worker=await asyncio.create_subprocess_exec(java,*args,cwd=remote,stdin=asyncio.subprocess.PIPE,stdout=asyncio.subprocess.PIPE,stderr=log)
   async def transfer(src,dest):
    try:
     while data:=await src.read(65536):
      dest.write(data);await dest.drain()
    finally:dest.write_eof()
   task=asyncio.create_task(transfer(channel.stdin,worker.stdin))
   try:
    await transfer(worker.stdout,channel.stdout)
    channel.exit(await worker.wait())
   finally:
    task.cancel()
    if worker.returncode is None:worker.kill();await worker.wait()
  listener=await asyncssh.create_server(Server,'127.0.0.1',0,server_host_keys=[hostkey],encoding=None,process_factory=serve)
  port=listener.get_port()
  known=root/'known_hosts';identity=root/'id';config=root/'config.ssh'
  known.write_bytes(f'[127.0.0.1]:{port} '.encode()+hostkey.export_public_key())
  identity.write_bytes(clientkey.export_private_key());identity.chmod(0o600)
  if os.name=='nt':
   account=sp.check_output(['whoami'],text=True).strip()
   sp.run(['icacls',str(identity),'/inheritance:r','/grant:r',account+':F'],check=True,stdout=log)
  config.write_text(f'Host testnode\n  HostName 127.0.0.1\n  Port {port}\n  User tester\n  IdentityFile "{identity.as_posix()}"\n  IdentitiesOnly yes\n  UserKnownHostsFile "{known.as_posix()}"\n',encoding='utf8')
  def test():
   mods=root/'config/mods';mods.mkdir(parents=True);shutil.copy2(servermod,mods)
   shutil.copy2(servermod,remote/'worker.jar');shutil.copy2(stock/(v+'.jar'),remote/'server.jar')
   s=Process(root,log,'-Xmx2g','-Dmmcps.nodes=testnode','-Dmmcps.sshConfig='+str(config),'-jar',stock/(v+'.jar'),'config port '+available_port()+',campaign')
   try:
    s.expect('战役就绪',40)
    s.cmd('campprocess heap 512','-Xmx512m')
    s.cmd('multi on','并行模式已开启')
    s.cmd('multi open erekir','已开放 erekir')
    s.cmd('campprocess migrate erekir 10 process testnode','区块热切换完成')
    s.cmd('campprocess status','新分区默认模式');s.expect('erekir 10 · testnode · PID')
    s.cmd('camplife pin erekir 10 30','已常驻')
    sleep(2)
    def tick():
     s.cmd('multi list','并行区块 2/')
     return int(s.expect('erekir 10 · ').split('tick ')[1].split()[0])
    start=tick();sleep(2);assert tick()>start+20
    s.cmd('campperf save erekir 10','已保存分区')
    s.cmd('campprocess migrate erekir 10 process local','区块热切换完成')
    assert tick()>=start
    # The candidate has the same classes but a different artifact hash. Old world must survive.
    with (remote/'worker.jar').open('ab') as f:f.write(b'fixture mismatch')
    s.cmd('campprocess migrate erekir 10 process testnode','热切换未完成')
    s.cmd('campprocess status','新分区默认模式');s.expect('erekir 10 · local · PID')
    assert tick()>start
    s.cmd('multi off home','集合 serpulo')
    print('PASS localhost SSH, staged data, migration back, JAR mismatch rejected, original world kept')
   except Exception:
    for path in root.glob('config/campaign-workers/*/worker.log'):print(path.read_text('utf8',errors='replace')[-1200:])
    raise
   finally:s.close()
  try:await asyncio.to_thread(test)
  finally:listener.close();await listener.wait_closed()
if __name__=='__main__':asyncio.run(main())
