package fr.vyral.protostar.network;

/** Splits a quantity equally, offering what the modest ones left to the others. */
public final class FairShare {
	private FairShare() {
	}

	public static long[] split(long[] wanted, long available) {
		long[] granted = new long[wanted.length];
		while (available > 0) {
			int hungry = 0;
			for (int index = 0; index < wanted.length; index++) {
				if (granted[index] < wanted[index]) {
					hungry++;
				}
			}
			if (hungry == 0) {
				break;
			}
			long part = Math.max(1, available / hungry);
			for (int index = 0; index < wanted.length && available > 0; index++) {
				long given = Math.min(Math.min(part, wanted[index] - granted[index]), available);
				granted[index] += given;
				available -= given;
			}
		}
		return granted;
	}
}
