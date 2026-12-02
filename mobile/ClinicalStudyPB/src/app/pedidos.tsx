import { View } from 'react-native';
import { ListaPedidos } from '@/components/ListaPedidos';
import { estilos } from '@/components/ui';

// Meus pedidos (RQ-T126-07): pedidos de reagendamento (e, depois, de retirada) com a resposta do coordenador
export default function PedidosScreen() {
  return (
    <View style={estilos.tela}>
      <ListaPedidos />
    </View>
  );
}
