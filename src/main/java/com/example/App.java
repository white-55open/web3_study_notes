package com.example;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;

import cn.hutool.setting.dialect.Props;
import cn.hutool.setting.dialect.PropsUtil;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Event;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.protocol.core.methods.response.EthGasPrice;
import org.web3j.protocol.core.methods.response.EthGetTransactionReceipt;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.core.methods.response.EthTransaction;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;
import org.web3j.tx.Transfer;
import org.web3j.utils.Convert;

import lombok.Getter;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

/**
 * Hello world!
 */
@Slf4j
public class App {
    public static enum ERC20Method {
        BALANCE_OF("balanceOf"),
        TRANSFER("transfer");

        @Getter
        private String code;

        private ERC20Method(String code) {
            this.code = code;
        }
    }

    public static enum TokenType {
        ETH("ETH", StrUtil.EMPTY),
        USDT("USDT", "0x016eB4677C75261BE60a381Ab70713f800F67D1b"),
        USDT2("USDT2", "0x73efa9c5db92d8EFB289F2e6362d3687b332312b"),
        USDT3("USDT3", "0xe06E7d91696fa5344184548752B64A277E3789CA"),
        USDT6("USDT6", "0x1E31146a3B74fA5920e8aD185D0Ef062C2a2FC70"),
        USDT7("USDT7", "0xE26c273905ED387A29C6da56cb0123500d889E5c"),
        USDT_PROXY("USDT_PROXY", "0x468992cA697E58458C0c2765b963A338105Ac118");

        @Getter
        private String code;
        @Getter
        private String contractAddress;

        private TokenType(String code, String contractAddress) {
            this.code = code;
            this.contractAddress = contractAddress;
        }

        public boolean codeEquals(String code) {
            return this.getCode().equals(code);
        }
    }

    private static final Event TRANSFER_EVENT = new Event(
            "Transfer",
            List.of(
                    new TypeReference<Address>(true) {
                    }, // from
                    new TypeReference<Address>(true) {
                    }, // to
                    new TypeReference<Uint256>() {
                    } // value
            ));

    @SneakyThrows
    public static void main(String[] args) throws IOException {
        // 配置你的敏感信息配置文件在用户目录下
        var configPath = System.getProperty("user.home")
                + "/web3_test_config/local.properties";
        Props props = PropsUtil.get(configPath);
        String rpcApiKey = props.get("rpcNode.alchemy.apikey").toString();
        String addr1 = props.get("addr1").toString();
        String addr1PrivateKey = props.get("addr1.privateKey").toString();
        String addr2 = props.get("addr2").toString();
        String addr2PrivateKey = props.get("addr2.privateKey").toString();


        var tokenType = TokenType.USDT_PROXY;
        String contractAddress = tokenType.getContractAddress();
        var transferCount = TokenType.ETH.equals(tokenType) ? "0.000002" : "50000000";
        String rpcUrl = "https://eth-sepolia.g.alchemy.com/v2/" + rpcApiKey;
        Credentials addr1Cred = Credentials.create(addr1PrivateKey);
        var addr2Cred = Credentials.create(addr2PrivateKey);
        Web3j rpcNode = Web3j.build(new HttpService(rpcUrl));
        log.info(String.format("当前网络：%s", rpcNode.ethChainId().send().getChainId()));

        // transfer事件签名hash
        // 0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef
        String topic0 = EventEncoder.encode(TRANSFER_EVENT);
        log.info("topic0 is " + topic0);

        // 创建合约监听
        EthFilter filter = new EthFilter(DefaultBlockParameterName.LATEST, DefaultBlockParameterName.LATEST,
                contractAddress).addSingleTopic(topic0);
        rpcNode.ethLogFlowable(filter).subscribe(ethLog -> {
            printEthLogParameters(ethLog);
            // topics 存放事件的所有索引，第一个默认为事件签名hash，后面的为事件中的带有索引的参数，
            // 即智能合约使用idnexed标记的参数，topics最多支持4个
            List<String> topics = ethLog.getTopics();
            // 第一个是事件签名hash，transfer的为
            // 0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef
            log.info("topics:" + ArrayUtil.toString(topics));

            String from = FunctionReturnDecoder.decodeIndexedValue(topics.get(1), new TypeReference<Address>() {
            }).toString();
            String to = FunctionReturnDecoder.decodeIndexedValue(topics.get(2), new TypeReference<Address>() {
            }).toString();
            // data部分存放事件中没有indexed索引的参数，这里第一个为value，即数量
            List<Type> nonIndexedValues = FunctionReturnDecoder.decode(ethLog.getData(),
                    TRANSFER_EVENT.getNonIndexedParameters());
            String value = nonIndexedValues.get(0).getValue().toString();

            log.info("====== ERC20 Transfer ======");
            log.info("from: " + from);
            log.info("to: " + to);
            log.info("value: " + value);

            queryTransactionReceipt(rpcNode, ethLog.getTransactionHash());
        }, error -> {
            log.error("listen error.", error);
        });

        log.info("address[{}] latest nonce is : {}", addr1, rpcNode.ethGetTransactionCount(addr1, DefaultBlockParameterName.LATEST).send().getTransactionCount());
        log.info("address[{}] latest nonce is : {}", addr2, rpcNode.ethGetTransactionCount(addr2, DefaultBlockParameterName.LATEST).send().getTransactionCount());
        log.info("address[{}] pending nonce is : {}", addr1, rpcNode.ethGetTransactionCount(addr1, DefaultBlockParameterName.PENDING).send().getTransactionCount());
        log.info("address[{}] pending nonce is : {}", addr2, rpcNode.ethGetTransactionCount(addr2, DefaultBlockParameterName.PENDING).send().getTransactionCount());

        printBalance(rpcNode, tokenType, addr1);
        printBalance(rpcNode, tokenType, addr2);
        doTrade(rpcNode, tokenType, addr2Cred, addr1, transferCount);
        printBalance(rpcNode, tokenType, addr1);
        printBalance(rpcNode, tokenType, addr2);
    }

    private static void printEthLogParameters(Log ethLog) {
        log.info("========== LOG ==========");
        log.info("address      = " + ethLog.getAddress());
        log.info("blockNumber  = " + ethLog.getBlockNumber());
        log.info("blockHash    = " + ethLog.getBlockHash());
        log.info("txHash       = " + ethLog.getTransactionHash());
        log.info("txIndex      = " + ethLog.getTransactionIndex());
        log.info("logIndex     = " + ethLog.getLogIndex());
        log.info("removed      = " + ethLog.isRemoved());
        log.info("data         = " + ethLog.getData());
        log.info("type         = " + ethLog.getType());
        log.info("topics:");

        for (int i = 0; i < ethLog.getTopics().size(); i++) {
            log.info("  topic[" + i + "] = " + ethLog.getTopics().get(i));
        }
        log.info("=========================");
    }

    @SneakyThrows
    private static void queryTransactionReceipt(Web3j rpcNode, String txHash) {
        EthGetTransactionReceipt receiptResp = rpcNode.ethGetTransactionReceipt(txHash).send();
        log.info(String.format("[%s] txReceipt is present : %s", txHash,
                receiptResp.getTransactionReceipt().isPresent()));
    }

    @SneakyThrows
    private static void queryTransaction(Web3j rpcNode, String txHash) {
        EthTransaction tx = rpcNode.ethGetTransactionByHash(txHash).send();
        log.info(String.format("[%s] isPresent : %s", txHash, tx.getTransaction().isPresent()));
    }

    @SneakyThrows
    private static void doTrade(Web3j rpcNode, TokenType tokenType, Credentials fromCred,
                                String toAddr, String amount) {
        if (TokenType.ETH.equals(tokenType)) {
            doTradeETH(rpcNode, tokenType, fromCred, toAddr, amount);
        } else {
            doTradeToken(rpcNode, tokenType, fromCred, toAddr, amount);
        }
    }

    @SneakyThrows
    private static BigInteger getCurrGasPrice(Web3j rpcNode) {
        EthGasPrice gasPriceResponse = rpcNode.ethGasPrice().send();
        return gasPriceResponse.getGasPrice();
    }

    private static void doTradeToken(Web3j rpcNode, TokenType tokenType, Credentials fromCred,
                                     String toAddr, String amount)
            throws Exception {

        log.info("latest nonce = " +
                rpcNode.ethGetTransactionCount(fromCred.getAddress(), DefaultBlockParameterName.LATEST).send()
                        .getTransactionCount());

        log.info("pending nonce = " +
                rpcNode.ethGetTransactionCount(fromCred.getAddress(), DefaultBlockParameterName.PENDING).send()
                        .getTransactionCount());

        log.info("[ACCOUNT]");
        log.info("from = " + fromCred.getAddress());

        BigInteger nonce = rpcNode.ethGetTransactionCount(
                fromCred.getAddress(),
                DefaultBlockParameterName.LATEST).send().getTransactionCount();
        log.info("[NONCE]");
        log.info("nonce = " + nonce);

        BigInteger gasPrice = rpcNode.ethGasPrice().send().getGasPrice();
        BigInteger gasLimit = BigInteger.valueOf(100000);
        log.info("[GAS]");
        log.info("gasPrice = " + gasPrice);
        log.info("gasLimit = " + gasLimit);
        log.info("estimatedFee(max) = " + gasPrice.multiply(gasLimit));

        var contractAddress = tokenType.getContractAddress();
        BigInteger amountNumber = new BigInteger(amount);
        Function function = new Function(
                ERC20Method.TRANSFER.getCode(),
                Arrays.asList(new Address(toAddr), new Uint256(amountNumber)),
                Collections.emptyList());
        RawTransactionManager manager = new RawTransactionManager(rpcNode, fromCred);
        String encoded = FunctionEncoder.encode(function);

        log.info("[TX DATA]");
        log.info("to = " + contractAddress);
        log.info("value = " + BigInteger.ZERO);
        log.info("data = " + encoded);

        EthSendTransaction tx = manager.sendTransaction(
                gasPrice,
                BigInteger.valueOf(100000),
                contractAddress,
                encoded,
                BigInteger.ZERO);

        String txHash = tx.getTransactionHash();
        log.info("[SEND RESULT]");
        log.info("txHash = " + txHash);
        log.info("hasError = " + tx.hasError());

        if (tx.hasError()) {
            log.info("error = " + tx.getError().getMessage());
        } else {
            log.info("trade success, txHash is : " + txHash);
            queryTransaction(rpcNode, txHash);
        }
    }

    private static void doTradeETH(Web3j rpcNode, TokenType tokenType, Credentials fromCred,
                                   String toAddr, String amount)
            throws Exception {
        BigDecimal amountNumber = new BigDecimal(amount);
        TransactionReceipt transactionReceipt = Transfer
                .sendFunds(rpcNode, fromCred, toAddr, amountNumber, Convert.Unit.ETHER).send();
        log.info("trade success: " + transactionReceipt.getTransactionHash());
    }

    @SneakyThrows
    private static void printBalance(Web3j rpcNode, TokenType tokenType, String addr1) {
        if (TokenType.ETH.equals(tokenType)) {
            printBalanceETH(rpcNode, addr1);
        } else {
            printBalanceToken(rpcNode, tokenType, addr1);
        }
    }

    private static void printBalanceToken(Web3j rpcNode, TokenType tokenType, String addr1) throws IOException {
        var contractAddress = tokenType.getContractAddress();
        var operatorAddress = addr1;
        var function = new Function(ERC20Method.BALANCE_OF.getCode(), Arrays.asList(new Address(addr1)),
                Arrays.asList(new TypeReference<Uint256>() {
                }));

        String data = FunctionEncoder.encode(function);
        Transaction tx = Transaction.createEthCallTransaction(
                operatorAddress,
                contractAddress,
                data);
        EthCall response = rpcNode.ethCall(tx, DefaultBlockParameterName.LATEST).send();
        var result = FunctionReturnDecoder.decode(
                response.getValue(),
                function.getOutputParameters());

        BigInteger balance = ((Uint256) result.get(0))
                .getValue();

        log.info(String.format("token[%s]:%s", tokenType.getCode(), balance));
    }

    private static void printBalanceETH(Web3j rpcNode, String addr1) throws IOException {
        BigInteger balanceWei = rpcNode.ethGetBalance(addr1,
                        DefaultBlockParameterName.LATEST)
                .send().getBalance();
        BigDecimal balanceEth = Convert.fromWei(
                new BigDecimal(balanceWei),
                Convert.Unit.ETHER);

        log.info(String.format("balanceWei:%s", balanceWei));
        log.info(String.format("balanceEth:%s", balanceEth));
    }
}