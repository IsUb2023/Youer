from pathlib import Path
import re, json, subprocess, sys
root=Path(sys.argv[1]).resolve()
rev='2eae1b1f7318907cd9b6552e59156f6dc619b6cc'
def upstream(path):
    return subprocess.check_output(['git','-C',root,'show',rev+':'+path],text=True)
out=Path('build/src')
def emit(name,data):
    p=out/name
    p.parent.mkdir(parents=True,exist_ok=True)
    p.write_text(data.replace('ca.spottedleaf.moonrise','dev.youer.light'))
mixins=[]
def source(path):
    return upstream('src/main/java/ca/spottedleaf/moonrise/'+path+'.java')
for name in ['common/util/WorldUtil']+['patches/starlight/'+x for x in
  ['chunk/StarlightChunk','blockstate/StarlightAbstractBlockState','util/SaveUtil',
   'light/SWMRNibbleArray','light/StarLightEngine','light/SkyStarLightEngine','light/BlockStarLightEngine','light/StarLightInterface']]+[
   'mixin/starlight/'+x for x in ['blockstate/BlockStateBaseMixin','chunk/ChunkAccessMixin','chunk/EmptyLevelChunkMixin','chunk/ImposterProtoChunkMixin','chunk/LevelChunkMixin','world/ChunkSerializerMixin']]:
    s=source(name)
    if name.startswith('mixin/'):
        mixins.append(name[6:].replace('/','.'))
    if name.endswith('BlockStateBaseMixin'):
        s=s.replace('    @Shadow\n    protected BlockBehaviour.BlockStateBase.Cache cache;','')
    if name.endswith('ChunkAccessMixin'):
        s=s.split('    @Redirect')[0].rsplit('    /**',1)[0]+'}\n'
        s=s.replace('this.skyLightSources = null;', '').replace('Remove unused skylight sources, and initialise','Initialise')
    if name.endswith('/LevelChunkMixin'):
        s=s.split('    @Redirect')[0].rsplit('    /**',1)[0]+'}\n'
    if name.endswith('StarLightInterface'):
        s=s.split('    public static final class ServerLightQueue')[0]+'}\n'
        s=re.sub(r'import ca.spottedleaf.(?:concurrentutil|moonrise.patches.chunk_system).*?;\n','',s)
        s=s.replace('new ServerLightQueue(this)','new ClientLightQueue(this)')
        s=s[:s.index('    public ServerLightQueue getServerLightQueue')] + s[s.index('    public boolean hasSkyLight()'):]
        s=s.replace('((ChunkSystemLevel)this.world).moonrise$getAnyChunkIfLoaded(chunkX, chunkZ)','(ChunkAccess)this.lightAccess.getChunkForLighting(chunkX, chunkZ)')
        s=s.replace('MultiThreadedQueue','java.util.ArrayDeque')
        marker="""    private interface SnapshotReader extends LayerLightEventListener {}
    public static DataLayer packetCopy(DataLayer data, LayerLightEventListener source) {
        if (source instanceof SnapshotReader && data.getClass() == DataLayer.class) {
            dev.youer.light.TrafficHooks.LIGHT.increment();
            return data;
        }
        return data.copy();
    }
"""
        reader='new LayerLightEventListener() {'
        if s.count(reader)!=2 or s.count('.toVanillaNibble()')!=2:
            raise SystemExit('Re-check the two Starlight snapshot readers')
        s=s.replace(reader,'new SnapshotReader() {')
        s=s[:s.rindex('}')] + marker + '}\n'
    if name.endswith('SWMRNibbleArray') and 'new DataLayer(this.storageVisible.clone())' not in s:
        raise SystemExit('Re-check light snapshot isolation')
    if name.endswith('/StarLightEngine'):
        s=s.replace('import ca.spottedleaf.concurrentutil.util.IntegerUtil;','').replace('IntegerUtil.branchlessAbs','Math.abs').replace('IntegerUtil.getTrailingBit','Integer.lowestOneBit').replace('IntegerUtil.trailingZeros','Integer.numberOfTrailingZeros')
    s=s.replace('pollOrBlockAdds()', 'poll()')
    for idx in ('index','localIndex'):
        s=s.replace('states.get('+idx+')',f'states.get({idx} & 15, ({idx} >>> 8) & 15, ({idx} >>> 4) & 15)')
    if name.endswith('ChunkSerializerMixin'):
        s=s.replace('SaveUtil.saveLightHook(', 'if (dev.youer.light.Engine.active(world)) SaveUtil.saveLightHook(')
        s=s.replace('SaveUtil.loadLightHook(', 'if (dev.youer.light.Engine.active(serverLevel)) SaveUtil.loadLightHook(')
    emit(name+'.java',s)
resources=Path('build/classes')
resources.mkdir(exist_ok=True,parents=True)
(resources/'LICENSE-Moonrise.md').write_text(upstream('LICENSE.md'))
(resources/'youer-light.mixins.json').write_text(json.dumps(dict(required=True,minVersion="0.8",package='dev.youer.light.mixin',compatibilityLevel="JAVA_21",server=mixins+['WorldLight','ThreadedLight','UnloadMixin','WaitMixin','PaletteMixin','CandidateMap','CandidateHolder','TickView','SectionTypes','SectionLookup','PacketLight'],plugin='dev.youer.light.Selection',injectors=dict(defaultRequire=1)),indent=2))

