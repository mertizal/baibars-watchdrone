import { Redirect } from 'expo-router';
import { ActivityIndicator, View } from 'react-native';
import { useAuth } from '../src/auth/AuthProvider';
import { colors } from '../src/ui/theme';

export default function Index() {
  const { token, loading } = useAuth();
  if (loading) return <View style={{ flex: 1, backgroundColor: colors.ink, alignItems: 'center', justifyContent: 'center' }}><ActivityIndicator color={colors.mint} /></View>;
  return <Redirect href={token ? '/fleet' : '/login'} />;
}
