import { useState } from 'react';
import { ActivityIndicator, KeyboardAvoidingView, Platform, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { router } from 'expo-router';
import { useAuth } from '../src/auth/AuthProvider';
import { colors } from '../src/ui/theme';

export default function LoginScreen() {
  const { login } = useAuth();
  const [email, setEmail] = useState(''); const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false); const [error, setError] = useState('');
  async function submit() { setError(''); setBusy(true); try { await login(email, password); router.replace('/fleet'); } catch (e) { setError(e instanceof Error ? e.message : 'Giriş yapılamadı.'); } finally { setBusy(false); } }
  return <KeyboardAvoidingView style={s.page} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
    <View style={s.glow} /><View style={s.content}>
      <View style={s.brand}><View style={s.brandMark}><Text style={s.brandIcon}>✦</Text></View><Text style={s.brandName}>DRONEWATCH</Text><Text style={s.brandCaption}>FLEET INTELLIGENCE</Text></View>
      <View style={s.intro}><Text style={s.kicker}>OPERASYON MERKEZİ</Text><Text style={s.title}>Gökyüzünü{ '\n' }tek ekrandan izleyin.</Text><Text style={s.subtitle}>Filo durumuna gerçek zamanlı erişim için hesabınıza giriş yapın.</Text></View>
      <View style={s.form}><Text style={s.label}>E-POSTA</Text><TextInput style={s.input} value={email} onChangeText={setEmail} autoCapitalize="none" autoComplete="email" keyboardType="email-address" placeholder="name@company.com" placeholderTextColor={colors.muted} />
      <Text style={[s.label,{marginTop:18}]}>PAROLA</Text><TextInput style={s.input} value={password} onChangeText={setPassword} secureTextEntry placeholder="••••••••••••" placeholderTextColor={colors.muted} onSubmitEditing={submit} />
      {!!error && <Text style={s.error}>{error}</Text>}
      <Pressable style={({pressed})=>[s.button,pressed&&{opacity:.8}]} onPress={submit} disabled={busy}><Text style={s.buttonText}>{busy?'GİRİŞ YAPILIYOR':'GÜVENLİ GİRİŞ'}</Text>{busy?<ActivityIndicator color={colors.ink}/>:<Text style={s.arrow}>→</Text>}</Pressable></View>
      <Text style={s.footer}>DRONEWATCH  •  SECURE ACCESS</Text>
    </View>
  </KeyboardAvoidingView>;
}
const s=StyleSheet.create({page:{flex:1,backgroundColor:colors.ink},glow:{position:'absolute',width:300,height:300,borderRadius:160,backgroundColor:'#0D392F',opacity:.55,top:-90,right:-100},content:{flex:1,paddingHorizontal:28,justifyContent:'center',maxWidth:560,width:'100%',alignSelf:'center'},brand:{marginBottom:58},brandMark:{width:46,height:46,borderRadius:14,backgroundColor:colors.mint,alignItems:'center',justifyContent:'center',marginBottom:14},brandIcon:{fontSize:25,color:colors.ink},brandName:{fontSize:14,fontWeight:'800',letterSpacing:3,color:colors.text},brandCaption:{fontSize:9,letterSpacing:2,color:colors.muted,marginTop:4},intro:{marginBottom:34},kicker:{color:colors.mint,fontSize:10,fontWeight:'800',letterSpacing:2,marginBottom:14},title:{color:colors.text,fontSize:34,fontWeight:'700',lineHeight:40,letterSpacing:-1},subtitle:{color:colors.muted,fontSize:14,lineHeight:22,marginTop:12,maxWidth:340},form:{backgroundColor:colors.panel,borderColor:colors.line,borderWidth:1,borderRadius:20,padding:20},label:{color:colors.muted,fontSize:10,fontWeight:'800',letterSpacing:1.5,marginBottom:8},input:{height:50,borderColor:colors.line,borderWidth:1,borderRadius:11,paddingHorizontal:14,color:colors.text,fontSize:15,backgroundColor:'#0B1A22'},button:{height:54,backgroundColor:colors.mint,borderRadius:12,marginTop:24,paddingHorizontal:17,alignItems:'center',justifyContent:'space-between',flexDirection:'row'},buttonText:{color:colors.ink,fontSize:12,fontWeight:'900',letterSpacing:1},arrow:{color:colors.ink,fontSize:24,fontWeight:'400'},error:{color:colors.red,marginTop:12,fontSize:13},footer:{position:'absolute',bottom:30,alignSelf:'center',color:'#587078',fontSize:9,letterSpacing:2}});
